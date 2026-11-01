import { spawn } from 'node:child_process'
const p = spawn(process.execPath, ['node_modules/vite/bin/vite.js', ...['build','--config','apps/mobile/vite.config.ts','--outDir','../../dist-server']], { stdio: 'inherit', env: { ...process.env, VITE_DATA_MODE: 'SERVER' } })
p.on('exit', code => process.exit(code ?? 1))
