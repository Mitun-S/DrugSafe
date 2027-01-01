import { svelte } from '@sveltejs/vite-plugin-svelte'
import { defineConfig } from 'vite'

// Nothing from another address, no inline script. Compiled code (wasm) may run: it is the reader.
const policy = "default-src 'none'; script-src 'self' 'wasm-unsafe-eval'; worker-src 'self'; style-src 'self'; font-src 'self'; img-src 'self' blob:; connect-src 'self'; base-uri 'none'; form-action 'none'"
const guard = { name: 'guard', apply: 'build', transformIndexHtml: () => [{ tag: 'meta', attrs: { 'http-equiv': 'Content-Security-Policy', content: policy }, injectTo: 'head-prepend' }] }

export default defineConfig({
  base: './', // works under any address
  publicDir: '../app/src/main/assets', // the app's own models and sealed lists, byte for byte
  plugins: [svelte(), guard],
  worker: { format: 'es' },
  build: { assetsInlineLimit: 0, target: 'es2022', modulePreload: { polyfill: false }, chunkSizeWarningLimit: 2000 },
  server: { fs: { allow: ['..'] } },
})
