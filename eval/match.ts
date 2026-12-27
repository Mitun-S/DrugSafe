// Learn the weights and set the limits. The scores are in measure.ts.
//   node eval/match.ts           lists to Aug 2026 for weights, Sep and Oct for limits
import { writeFileSync } from 'node:fs'
import { batchLevel, compare, fold, size, words, type Pack, type Row, type Weights } from '../web/src/core/score.ts'
import { decide } from '../web/src/core/verdict.ts'
import { pick, read, sets, upTo, type Case } from './cases.ts'
import { WEIGHTS } from '../web/src/core/weights.ts'

function learn() {
  const rows = upTo('2026-08')
  const count = (o: Record<string, number>, k: string) => { o[k] = (o[k] ?? 0) + 1 }
  const B = { short: [{}, {}], mid: [{}, {}], long: [{}, {}] } as Record<string, Record<string, number>[]>
  const F = { exp: [{}, {}], maker: [{}, {}], product: [{}, {}] } as Record<string, Record<string, number>[]>
  const open = { ...WEIGHTS, common: undefined }
  const fields = (p: Pack, r: Row, side: 0 | 1) => {
    const s = compare({ ...p, batches: [r.batch] }, words(p.text), r, open)
    if (s) for (const k of ['exp', 'maker', 'product'] as const) if (s[k] !== 'missing') count(F[k][side], s[k])
  }
  const packs = rows.map(r => read(r))
  rows.forEach((r, i) => {
    count(B[size(fold(r.batch))][0], batchLevel(packs[i].batches[0], r.batch)); fields(packs[i], r, 0)
    for (let k = 0; k < 40; k++) { const o = pick(rows); if (o !== r) fields(packs[i], o, 1) }
  })
  for (let i = 0; i < rows.length; i += 4) for (const o of rows)
    if (o !== rows[i]) count(B[size(fold(o.batch))][1], batchLevel(packs[i].batches[0], o.batch))
  const ratio = ([m, u]: Record<string, number>[], keys: string[]) => {
    const sm = Object.values(m).reduce((a, b) => a + b, 0), su = Object.values(u).reduce((a, b) => a + b, 0)
    return Object.fromEntries(keys.map(k => [k, +Math.log2((((m[k] ?? 0) + 0.5) / (sm + 1)) / (((u[k] ?? 0) + 0.5) / (su + 1))).toFixed(2)]))
  }
  const levels = ['exact', 'lookalike', 'one', 'two']
  const w = {
    batch: Object.fromEntries(Object.entries(B).map(([k, v]) => [k, ratio(v, levels)])),
    exp: { ...ratio(F.exp, ['same', 'digit', 'different']), missing: 0 },
    maker: { ...ratio(F.maker, ['found', 'not_found']), missing: 0 },
    product: { ...ratio(F.product, ['found', 'not_found']), missing: 0 }, match: 0, near: 0,
  } as unknown as Weights
  // a common name such as paracetamol says less than a rare one: points by the share of listed medicines that carry the word
  const held = new Map<string, number>()
  for (const r of rows) for (const x of words(r.product + ' ' + r.brand)) held.set(x, (held.get(x) ?? 0) + 1)
  const m = F.product[0].found / (F.product[0].found + F.product[0].not_found)
  w.common = Object.fromEntries([...held].map(([x, n]) => [x, +Math.log2(m / (n / rows.length)).toFixed(2)] as const).filter(([, p]) => p < w.product.found).sort((a, b) => a[1] - b[1]))
  // A new batch often shares maker, medicine and expiry with an older listed one, so a code two characters away is weaker
  // proof than chance pairs suggest. Tried on Sep and Oct: any cut from 2 to 8 points gains 1.5 points of listed packs caught.
  w.batch.long.two = +(w.batch.long.two - 4).toFixed(2)
  // limits: the lowest that keep half of the allowed false matches, and just under the allowed 5% of extra questions, on Sep and Oct packs
  const { listed, fresh, sisters } = sets(['2026-09', '2026-10'], '2026-08', 3)
  const share = (list: Case[], want: string) => list.filter(c => decide(c.pack, c.rows, w).answer === want).length / list.length
  for (w.match = 5; share(fresh, 'MATCH') > 0.005 || share(sisters, 'MATCH') > 0.005; w.match += 0.5) if (w.match > 60) break
  for (w.near = 12; w.near < 40 && share(fresh, 'NEAR') > 0.045; w.near += 0.5);
  console.log('Sep and Oct: unlisted NEAR', share(fresh, 'NEAR'), 'listed caught', 1 - share(listed, 'NOT_LISTED'), 'listed MATCH', share(listed, 'MATCH'))
  writeFileSync(new URL('../web/src/core/weights.ts', import.meta.url),
    `// Written by: node eval/match.ts. Do not edit by hand.\nimport type { Weights } from './score.ts'\nexport const WEIGHTS: Weights = ${JSON.stringify(w, null, 1)}\n`)
  console.log(JSON.stringify(w))
}
learn()
