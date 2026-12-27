// The numbers we show must come from eval_manifest.json, and that file must fit the code and the list it was made from.
import { createHash } from 'node:crypto'
import { readFileSync, readdirSync } from 'node:fs'
import { expect, test } from 'vitest'
import { T } from '../src/i18n.ts'

const root = new URL('../../', import.meta.url), text = (p: string) => readFileSync(new URL(p, root), 'utf8')
const proof = JSON.parse(text('eval_manifest.json'))
const sha = (paths: string[]) => { const h = createHash('sha256'); for (const p of [...paths].sort()) h.update(p + '\0' + text(p).replaceAll('\r\n', '\n') + '\0'); return h.digest('hex') }

test('the results file was made from this code and this list', () => {
  const again = 'the scores are old: run  python -m eval.run'
  expect(sha(proof.code_files), again).toBe(proof.code_sha256)
  expect(sha(readdirSync(new URL('web/public/ledger/', root)).filter(f => f.endsWith('.json')).map(f => 'web/public/ledger/' + f)), again).toBe(proof.data_sha256)
})
test('no score is typed by hand in the app', () => {
  for (const f of readdirSync(new URL('web/src/screens/', root)).map(f => 'web/src/screens/' + f).concat('web/src/i18n.ts', 'web/src/App.tsx')) expect(text(f).replace("'< 0.01%'", '').match(/\d\s?%/g), f).toBeNull()
})
test('both languages show the same measures, missed marks included', () => {
  for (const w of [T.en, T.ta]) {
    for (const id of Object.keys(w.metrics)) expect(proof.metrics[id]?.met, id).toBeTypeOf('boolean')
    for (const id of Object.keys(w.methods)) expect(proof.tables.methods[id], id).toBeDefined()
    for (const [id, m] of Object.entries<{ met: boolean | null }>(proof.metrics)) if (m.met === false) expect(Object.keys(w.metrics), id).toContain(id)
  }
})
