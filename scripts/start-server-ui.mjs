import { spawn } from 'node:child_process'
const p = spawn(process.execPath, ['node_modules/vite/bin/vite.js', ...['--config','apps/mobile/vite.config.ts','--host','127.0.0.1','--port','5176']], { stdio: 'inherit', env: { ...process.env, VITE_DATA_MODE: 'SERVER' } })
p.on('exit', code => process.exit(code ?? 1))
