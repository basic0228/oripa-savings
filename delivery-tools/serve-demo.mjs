#!/usr/bin/env node
// Static local preview only. No business API, banking transport, database or dependencies.
import http from 'node:http'
import { readFile, stat } from 'node:fs/promises'
import { resolve, relative, extname, dirname, sep } from 'node:path'
import { fileURLToPath } from 'node:url'

for (const key of ['FINANCE_PROVIDER', 'VITE_FINANCE_PROVIDER']) {
  if (process.env[key] && process.env[key] !== 'MOCK') throw new Error('LIVE_DISABLED: this package only supports MOCK')
}
for (const key of ['ALLOW_LIVE_TRANSFERS', 'VITE_ALLOW_LIVE_TRANSFERS']) {
  if (process.env[key] && process.env[key] !== 'false') throw new Error('LIVE_DISABLED: transfers must remain disabled')
}
if (process.env.FINANCE_API_BASE_URL || process.env.FINANCE_CREDENTIAL_REF) throw new Error('LIVE_DISABLED: finance endpoint/credential settings are forbidden')
const args = process.argv.slice(2)
if (args.length && !(args.length === 2 && args[0] === '--port')) throw new Error('Usage: node serve-demo.mjs [--port 4173]')
const port = args.length ? Number(args[1]) : 4173
if (!Number.isInteger(port) || port < 1024 || port > 65535) throw new Error('Port must be an integer from 1024 to 65535')
const root = resolve(dirname(fileURLToPath(import.meta.url)), 'www')
await stat(resolve(root, 'index.html'))
const mime = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.css': 'text/css; charset=utf-8', '.png': 'image/png', '.svg': 'image/svg+xml', '.ico': 'image/x-icon' }
const securityHeaders = {
  'X-Content-Type-Options': 'nosniff',
  'Referrer-Policy': 'no-referrer',
  'Cache-Control': 'no-store',
  'Content-Security-Policy': "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'"
}
const server = http.createServer(async (req, res) => {
  for (const [key, value] of Object.entries(securityHeaders)) res.setHeader(key, value)
  if (!['GET', 'HEAD'].includes(req.method ?? '')) { res.writeHead(405, { Allow: 'GET, HEAD' }); res.end('Method not allowed'); return }
  // Only local Host is accepted; no bind to LAN and no proxy/fetch functionality.
  if (req.headers.host !== `127.0.0.1:${port}` && req.headers.host !== `localhost:${port}`) { res.writeHead(403); res.end('Local host only'); return }
  try {
    const raw = (req.url ?? '/').split('?')[0]
    const pathname = decodeURIComponent(raw)
    if (pathname.includes('\0') || pathname.includes('\\') || pathname.split('/').includes('..')) { res.writeHead(404); res.end('Not found'); return }
    if (pathname === '/favicon.ico') { res.writeHead(204); res.end(); return }
    if (pathname !== '/' && pathname !== '/index.html' && !pathname.startsWith('/assets/')) { res.writeHead(404); res.end('Not found'); return }
    const file = resolve(root, pathname === '/' ? 'index.html' : pathname.slice(1))
    const within = relative(root, file)
    if (!within || within.startsWith(`..${sep}`) || within === '..' || within.startsWith(sep)) { res.writeHead(404); res.end('Not found'); return }
    const content = await readFile(file)
    res.writeHead(200, { 'Content-Type': mime[extname(file)] ?? 'application/octet-stream', 'Content-Length': content.length })
    res.end(req.method === 'HEAD' ? undefined : content)
  } catch (error) { res.writeHead(error instanceof URIError ? 400 : 404); res.end('Not found') }
})
server.on('error', error => {
  console.error(error.code === 'EADDRINUSE' ? `Port ${port} is already in use. Choose another port: node serve-demo.mjs --port 4174` : 'Local preview could not start.')
  process.exitCode = 1
})
server.listen(port, '127.0.0.1', () => {
  console.log(`ORIPA_LOCAL_URL=http://127.0.0.1:${port}/`)
  console.log('MOCK DATA ONLY. NO REAL MONEY MOVES. Press Ctrl+C to stop.')
})
for (const signal of ['SIGINT', 'SIGTERM']) process.on(signal, () => server.close(() => process.exit(0)))
