"""Audit installed lock/JAR coordinates, never source, credentials or user data.

Only package ecosystem/name/version are sent to the public OSV API. No automatic
fix, install, build, registry credential, private file, or production access.
"""
import argparse
import datetime as dt
import hashlib
import io
import json
from pathlib import Path
import re
import urllib.request
import zipfile
import xml.etree.ElementTree as ET


def inventory(root, jar, test_report=None):
    lock_path = root / 'package-lock.json'
    lock = json.loads(lock_path.read_text(encoding='utf-8-sig'))
    result = {}
    for path, entry in lock.get('packages', {}).items():
        if not path or 'node_modules/' not in path or entry.get('link'):
            continue
        name = entry.get('name') or path.rsplit('node_modules/', 1)[1]
        if not re.fullmatch(r'(?:@[a-z0-9_.-]+/)?[a-z0-9_.-]+', name) or not entry.get('version'):
            raise ValueError('UNRECOGNIZED_NPM_COORDINATE')
        key = ('npm', name, entry['version'])
        item = result.setdefault(key, dict(ecosystem='npm', name=name, version=entry['version'], runtime=False))
        item['runtime'] |= not entry.get('dev', False)
    unresolved = []
    repo = root / '.local/m2'
    repo_jars = {}
    if repo.is_dir():
        for path in repo.rglob('*.jar'):
            repo_jars.setdefault(path.name, []).append(path)
    with zipfile.ZipFile(jar) as app:
        for entry in app.namelist():
            if not entry.startswith('BOOT-INF/lib/') or not entry.endswith('.jar'):
                continue
            with zipfile.ZipFile(io.BytesIO(app.read(entry))) as lib:
                props = [p for p in lib.namelist() if re.fullmatch(r'META-INF/maven/[^/]+/[^/]+/pom.properties', p)]
                found = False
                for p in props:
                    values = {}
                    for line in lib.read(p).decode('utf-8').splitlines():
                        if '=' in line and not line.startswith('#'):
                            k, v = line.split('=', 1); values[k.strip()] = v.strip()
                    if all(values.get(k) for k in ('groupId', 'artifactId', 'version')):
                        name = values['groupId'] + ':' + values['artifactId']
                        key = ('Maven', name, values['version'])
                        result[key] = dict(ecosystem='Maven', name=name, version=values['version'], runtime=True)
                        found = True
                if not found:
                    blob = app.read(entry)
                    matches = [p for p in repo_jars.get(Path(entry).name, []) if hashlib.sha256(p.read_bytes()).digest() == hashlib.sha256(blob).digest()]
                    for path in matches:
                        parts = path.relative_to(repo).parts
                        if len(parts) < 4:
                            continue
                        group, artifact, version = '.'.join(parts[:-3]), parts[-3], parts[-2]
                        result[('Maven', group + ':' + artifact, version)] = dict(ecosystem='Maven', name=group + ':' + artifact, version=version, runtime=True)
                        found = True
                    if not found:
                        # Filename-only guesses are not accepted as a clean scan.
                        unresolved.append(entry.removeprefix('BOOT-INF/lib/'))
    if test_report:
        prop = ET.parse(test_report).find(".//property[@name='java.class.path']")
        if prop is None:
            raise ValueError('TEST_CLASSPATH_MISSING')
        # Current Windows JVM classpath; read JARs only under the dedicated Maven cache.
        for entry in prop.attrib['value'].split(';'):
            path = Path(entry)
            if path.suffix != '.jar':
                continue
            parts = path.resolve().relative_to(repo.resolve()).parts
            if len(parts) < 4 or not path.is_file():
                raise ValueError('UNRECOGNIZED_TEST_COORDINATE')
            group, artifact, version = '.'.join(parts[:-3]), parts[-3], parts[-2]
            key = ('Maven', group + ':' + artifact, version)
            result.setdefault(key, dict(ecosystem='Maven', name=group + ':' + artifact, version=version, runtime=False))
    return sorted(result.values(), key=lambda x: (x['ecosystem'], x['name'], x['version'])), unresolved, hashlib.sha256(lock_path.read_bytes()).hexdigest(), hashlib.sha256(jar.read_bytes()).hexdigest()


def fetch(url, payload=None):
    body = None if payload is None else json.dumps(payload).encode()
    request = urllib.request.Request(url, data=body, headers={'Content-Type': 'application/json', 'User-Agent': 'oripa-local-coordinate-audit/1'})
    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, *args, **kwargs):
            return None
    with urllib.request.build_opener(NoRedirect()).open(request, timeout=40) as response:
        raw = response.read(16 * 1024 * 1024 + 1)
    if len(raw) > 16 * 1024 * 1024:
        raise ValueError('AUDIT_RESPONSE_TOO_LARGE')
    return json.loads(raw)


def audit(items, request=fetch):
    findings = []
    for offset in range(0, len(items), 100):
        batch = items[offset:offset + 100]
        pending = [(i, dict(package={'ecosystem': p['ecosystem'], 'name': p['name']}, version=p['version'])) for i, p in enumerate(batch)]
        ids = [set() for _ in batch]
        while pending:
            response = request('https://api.osv.dev/v1/querybatch', {'queries': [q for _, q in pending]})
            rows = response.get('results', [])
            if len(rows) != len(pending):
                raise ValueError('AUDIT_RESPONSE_INCOMPLETE')
            more = []
            for (i, q), row in zip(pending, rows):
                if row.get('error'):
                    raise ValueError('AUDIT_QUERY_FAILED')
                ids[i].update(v['id'] for v in row.get('vulns', []))
                if row.get('next_page_token'):
                    more.append((i, {**q, 'page_token': row['next_page_token']}))
            pending = more
        for item, vulnerabilities in zip(batch, ids):
            if vulnerabilities:
                findings.append({**item, 'advisories': sorted(vulnerabilities)})
    details = {}
    for identifier in sorted({v for f in findings for v in f['advisories']}):
        if not re.fullmatch(r'[A-Za-z0-9_.-]+', identifier):
            raise ValueError('INVALID_ADVISORY_ID')
        row = request('https://api.osv.dev/v1/vulns/' + identifier)
        details[identifier] = {k: row[k] for k in ('id', 'summary', 'withdrawn', 'aliases', 'severity', 'affected', 'references', 'modified') if k in row}
    return findings, details


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=Path(__file__).resolve().parents[1])
    parser.add_argument('--jar', type=Path, required=True)
    parser.add_argument('--output', type=Path, required=True)
    parser.add_argument('--test-report', type=Path)
    args = parser.parse_args()
    report = dict(ok=False, at=dt.datetime.now(dt.timezone.utc).isoformat(), sourceUploaded=False, automaticFix=False, productionAccess=False)
    try:
        items, unresolved, lock_hash, jar_hash = inventory(args.root, args.jar, args.test_report)
        report.update(packages=items, unresolvedJars=unresolved, lockSha256=lock_hash, jarSha256=jar_hash)
        findings, details = audit(items)
        report.update(ok=True, findings=findings, advisories=details, fullyIdentified=not unresolved)
    except Exception:
        report['code'] = 'DEPENDENCY_AUDIT_INCOMPLETE'
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(json.dumps({'ok': report['ok'], 'packages': len(report.get('packages', [])), 'affectedCoordinates': len(report.get('findings', [])), 'unresolvedJars': report.get('unresolvedJars', []), 'code': report.get('code')}))
    return 0 if report['ok'] else 1


if __name__ == '__main__':
    raise SystemExit(main())
