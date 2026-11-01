import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath } from 'node:url'

export default defineConfig(({ mode, command }) => {
  const env = { ...loadEnv(mode, process.cwd(), ''), ...process.env }
  if ((env.FINANCE_PROVIDER ?? 'MOCK') !== 'MOCK' || (env.VITE_FINANCE_PROVIDER ?? 'MOCK') !== 'MOCK') {
    throw new Error('MOCK_ONLY: LIVE finance configuration is forbidden in this MVP')
  }
  if (env.FINANCE_API_BASE_URL || env.FINANCE_CREDENTIAL_REF || env.FINANCE_API_KEY || env.VITE_FINANCE_API_KEY) throw new Error('MOCK_ONLY: finance endpoint/credentials forbidden')
  if ((env.ALLOW_LIVE_TRANSFERS ?? 'false') !== 'false' || (env.VITE_ALLOW_LIVE_TRANSFERS ?? 'false') !== 'false') throw new Error('LIVE_DISABLED: ALLOW_LIVE_TRANSFERS must be false')
  return {
    root: fileURLToPath(new URL('.', import.meta.url)), plugins: [vue(), {
      name: 'local-catalog-images',
      transformIndexHtml(html: string) {
        // Explicit publication and local SERVER previews use the same four image origins.
        // Script, connect, frame and authentication policies remain unchanged.
        if (env.VITE_DATA_MODE !== 'SERVER' || (command !== 'serve' && env.VITE_CATALOG_PUBLISHED !== 'true')) return html
        return html.replace("img-src 'self' data:;", "img-src 'self' data: https://cards.image.pokemonkorea.co.kr https://data1.pokemonkorea.co.kr https://pokemonkorea.co.kr https://www.pokemonkorea.co.kr;")
      },
    }],
    server: { headers: { 'Cache-Control':'no-store' }, host: '127.0.0.1', port: 5173, strictPort: true, proxy: { '/api': { target: 'http://127.0.0.1:8087', changeOrigin: true } }, fs: { allow: [fileURLToPath(new URL('../..', import.meta.url))] } },
    build: { outDir: '../../dist', emptyOutDir: true }
  }
})
