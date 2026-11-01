import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath } from 'node:url'

export default defineConfig(({ mode }) => {
  const env = { ...loadEnv(mode, process.cwd(), ''), ...process.env }
  if ((env.FINANCE_PROVIDER ?? 'MOCK') !== 'MOCK' || (env.VITE_FINANCE_PROVIDER ?? 'MOCK') !== 'MOCK') {
    throw new Error('MOCK_ONLY: LIVE finance configuration is forbidden in this MVP')
  }
  if (env.FINANCE_API_BASE_URL || env.FINANCE_CREDENTIAL_REF || env.FINANCE_API_KEY || env.VITE_FINANCE_API_KEY) throw new Error('MOCK_ONLY: finance endpoint/credentials forbidden')
  if ((env.ALLOW_LIVE_TRANSFERS ?? 'false') !== 'false' || (env.VITE_ALLOW_LIVE_TRANSFERS ?? 'false') !== 'false') throw new Error('LIVE_DISABLED: ALLOW_LIVE_TRANSFERS must be false')
  return {
    root: fileURLToPath(new URL('.', import.meta.url)), plugins: [vue()],
    server: { headers: { 'Cache-Control':'no-store' }, host: '127.0.0.1', port: 5173, strictPort: true, proxy: { '/api': { target: 'http://127.0.0.1:8087', changeOrigin: true } }, fs: { allow: [fileURLToPath(new URL('../..', import.meta.url))] } },
    build: { outDir: '../../dist', emptyOutDir: true }
  }
})
