import { createHash } from 'node:crypto'
import { readdirSync, readFileSync, statSync, writeFileSync } from 'node:fs'
import { join, relative } from 'node:path'
import react from '@vitejs/plugin-react'
import { defineConfig, type Plugin } from 'vite'

/** Writes sw.js with the exact list of files the phone must keep for offline use. */
function offline(): Plugin {
  return {
    name: 'offline', apply: 'build',
    closeBundle() {
      const out = 'dist', files: string[] = [], hash = createHash('sha256')
      const walk = (d: string) => { for (const f of readdirSync(d).sort()) { const p = join(d, f); if (statSync(p).isDirectory()) walk(p); else if (f !== 'sw.js') { files.push(relative(out, p).replaceAll('\\', '/')); hash.update(readFileSync(p)) } } }
      walk(out)
      const sw = readFileSync('src/sw.js', 'utf8').replace('__FILES__', JSON.stringify(['./', ...files])).replace('__NAME__', `drugsafe-${hash.digest('hex').slice(0, 8)}-${files.length + 1}`)
      writeFileSync(join(out, 'sw.js'), sw)
    },
  }
}
export default defineConfig({ base: './', plugins: [react(), offline()], worker: { format: 'es' }, build: { target: 'es2022', assetsInlineLimit: 0 } })
