import { mkdir, readdir, copyFile, readFile, writeFile } from 'node:fs/promises'
import { dirname, resolve, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { createHash } from 'node:crypto'
const project = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const delivery = resolve(project, 'deliverables')
export const stage = join(delivery, 'oripa-ui-demo-v1')
await mkdir(delivery, { recursive: true })
await mkdir(stage) // Intentionally refuses an existing directory; never mixes old files.
await mkdir(join(stage, 'www', 'assets'), { recursive: true })
for (const entry of await readdir(join(project, 'dist'), { withFileTypes: true })) {
  if (entry.name !== 'index.html' && entry.name !== 'assets') throw new Error(`Unexpected build entry: ${entry.name}`)
}
await copyFile(join(project, 'dist', 'index.html'), join(stage, 'www', 'index.html'))
for (const entry of await readdir(join(project, 'dist', 'assets'), { withFileTypes: true })) {
  if (!entry.isFile() || !/^[\w.-]+\.(js|css)$/.test(entry.name)) throw new Error('Unexpected asset; package build stopped')
  await copyFile(join(project, 'dist', 'assets', entry.name), join(stage, 'www', 'assets', entry.name))
}
for (const [source, target] of [['serve-demo.mjs', 'serve-demo.mjs'], ['START.cmd', 'START.cmd'], ['README-delivery.txt', 'README.txt']]) {
  const bytes = await readFile(join(project, 'delivery-tools', source))
  await writeFile(join(stage, target), source === 'START.cmd' ? bytes.toString('utf8').replace(/\r?\n/g, '\r\n') : bytes)
}
await mkdir(join(stage, 'licenses'))
const versions = JSON.parse(await readFile(join(project, 'package.json'), 'utf8')).dependencies
for (const name of ['vue', 'pinia', 'vue-router']) await copyFile(join(project, 'node_modules', name, 'LICENSE'), join(stage, 'licenses', `${name}-LICENSE.txt`))
await writeFile(join(stage, 'THIRD_PARTY_NOTICES.txt'), `Bundled runtime libraries (no node_modules included):\n${Object.entries(versions).map(([name, version]) => `${name} ${version} — MIT; see licenses/${name}-LICENSE.txt`).join('\n')}\nOriginal geometric card art: created for this ORIPA mock demo. No third-party character/card images.\n`)
const distFiles = ['index.html', ...(await readdir(join(project, 'dist', 'assets'))).map(name => `assets/${name}`)]
const fingerprint = []
for (const name of distFiles) { const bytes = await readFile(join(project, 'dist', name)); fingerprint.push({ path: `www/${name}`, bytes: bytes.length, sha256: createHash('sha256').update(bytes).digest('hex') }) }
await writeFile(join(delivery, 'dist-fingerprint.json'), JSON.stringify(fingerprint, null, 2))
console.log(JSON.stringify({ stage, includedBuildFiles: fingerprint }, null, 2))
