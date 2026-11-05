"""Retrieve the exact embedded Boot tools artifact from Maven Central for identity.
This is an audit cache, never an app dependency install or a credential operation.
"""
import hashlib
from pathlib import Path
import sys
import urllib.request
import zipfile

root = Path(sys.argv[1]); jar = Path(sys.argv[2])
name = 'spring-boot-jarmode-tools'; version = '3.5.16'
coordinate = f'org/springframework/boot/{name}/{version}/{name}-{version}.jar'
url = 'https://repo.maven.apache.org/maven2/' + coordinate
with urllib.request.urlopen(url, timeout=40) as response: data = response.read(4 * 1024 * 1024)
with urllib.request.urlopen(url + '.sha1', timeout=40) as response: expected = response.read(1024).decode().split()[0]
with zipfile.ZipFile(jar) as source: embedded = source.read(f'BOOT-INF/lib/{name}-{version}.jar')
if hashlib.sha1(data).hexdigest() != expected or data != embedded:
    raise SystemExit('AUDIT_ARTIFACT_IDENTITY_MISMATCH')
target = root / '.local/m2' / coordinate
target.parent.mkdir(parents=True, exist_ok=True)
target.write_bytes(data)
print('Embedded Boot tools bytes match the TLS Maven Central artifact and its published checksum; audit cache only.')
