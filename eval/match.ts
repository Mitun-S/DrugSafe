// Learn the weights, set the limits, then test on the held-out month.
//   node eval/match.ts learn     lists to Aug 2026 for weights, Sep and Oct for limits
//   node eval/match.ts test      Nov 2026 once, writes eval/match_results.json
// The packs carry real listed codes, makers and products. The reading errors are simulated here;
// photo results are measured separately.
import { readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { batchLevel, compare, edits, fold, norm, size, words, type Pack, type Row, type Weights } from '../web/src/core/score.ts'
import { decide } from '../web/src/core/verdict.ts'
import { merge } from '../web/src/core/pack.ts'
import { WEIGHTS } from '../web/src/core/weights.ts'

const dir = new URL('../web/public/ledger/', import.meta.url)
const all = merge(readdirSync(dir).filter(f => /^(base|update)-/.test(f)).map(f => JSON.parse(readFileSync(new URL(f, dir), 'utf8')))).rows
let seed = 1
const rnd = () => { seed = (seed + 0x6d2b79f5) | 0; let t = Math.imul(seed ^ (seed >>> 15), 1 | seed); t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t; return ((t ^ (t >>> 14)) >>> 0) / 4294967296 }
const pick = <T,>(a: ArrayLike<T>) => a[Math.floor(rnd() * a.length)]
const LOOKS: Record<string, string> = { O: '0', 0: 'O8', I: '1', 1: 'I7L', L: '1', S: '5', 5: 'S6', B: '8', 8: 'B3', Z: '2', 2: 'Z', G: '6', 6: 'G5', 3: '8', 7: '1' }

/** Reading errors: about 3 in 100 characters on clear print, 8 in 100 on worn print. */
function misread(s: string, rate: number) {
  return [...s].map(c => {
    if (rnd() > rate) return c
    const r = rnd()
    if (r < 0.65 && LOOKS[c.toUpperCase()]) return pick(LOOKS[c.toUpperCase()])
    return r < 0.85 ? pick('ABCDEFGHJKLMNPRSTUVWXYZ0123456789') : r < 0.95 ? '' : c + pick('1I0')
  }).join('')
}
function read(row: Row, code = row.batch): Pack {
  const rate = rnd() < 0.7 ? 0.03 : 0.08
  let exp = rnd() < 0.1 ? '' : row.exp
  if (exp && rnd() < 0.05) { const i = pick([3, 5, 6]); exp = exp.slice(0, i) + pick('0123456789') + exp.slice(i + 1) }
  const text = [rnd() < 0.7 ? misread(row.maker, rate) : '', rnd() < 0.85 ? misread(row.product + ' ' + row.brand, rate) : ''].join(' ')
  return { batches: [misread(code, rate)], exp, text }
}
/** A code the same maker could have used: one character changed near the end. */
function sister(row: Row, taken: Set<string>) {
  for (let k = 0; k < 20; k++) {
    const spots = [...row.batch].map((c, i) => [c, i] as const).filter(([c]) => /[A-Z0-9]/i.test(c)).slice(-3)
    if (!spots.length) return null
    const [c, i] = pick(spots)
    const to = pick(/\d/.test(c) ? '0123456789' : 'ACEFHJKMNPRTUVWXY')
    const code = row.batch.slice(0, i) + to + row.batch.slice(i + 1)
    if (!taken.has(fold(code))) return code
  }
  return null
}
const upTo = (m: string) => all.filter(r => r.months[0] <= m)
const firstIn = (...m: string[]) => all.filter(r => m.includes(r.months[0]))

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
  // limits: the lowest that keep half of the allowed false matches, and just under the allowed 5% of extra questions, on Sep and Oct packs
  const { listed, fresh, sisters } = sets(['2026-09', '2026-10'], '2026-08', 3)
  const share = (list: Case[], want: string) => list.filter(c => decide(c.pack, c.rows, w).answer === want).length / list.length
  for (w.match = 5; share(fresh, 'MATCH') > 0.005 || share(sisters, 'MATCH') > 0.005; w.match += 0.5) if (w.match > 60) break
  for (w.near = 12; w.near < 40 && share(fresh, 'NEAR') > 0.045; w.near += 0.5);
  console.log('Sep and Oct: unlisted NEAR', share(fresh, 'NEAR'), 'listed caught', 1 - share(listed, 'NOT_LISTED'), 'listed MATCH', share(listed, 'MATCH'))
  writeFileSync(new URL('../web/src/core/weights.ts', import.meta.url),
    `// Written by: node eval/match.ts learn. Do not edit by hand.\nimport type { Weights } from './score.ts'\nexport const WEIGHTS: Weights = ${JSON.stringify(w, null, 1)}\n`)
  console.log(JSON.stringify(w))
}

type Case = { pack: Pack; rows: Row[]; row: Row }
function sets(months: string[], before: string, draws = 1) {
  const old = upTo(before), now = upTo(months.at(-1)!), packs = firstIn(...months)
  const taken = new Set(now.map(r => fold(r.batch)))
  const known = (r: Row) => old.some(o => norm(o.batch) === norm(r.batch) && o.maker.slice(0, 5).toLowerCase() === r.maker.slice(0, 5).toLowerCase())
  const listed: Case[] = [], fresh: Case[] = [], sisters: Case[] = []
  for (let d = 0; d < draws; d++) for (const row of packs) {
    const pack = read(row)
    listed.push({ pack, rows: now, row })
    if (!known(row)) fresh.push({ pack, rows: old, row }) // the same pack, before the update that lists it
    const s = sister(row, taken)
    if (s) sisters.push({ pack: read(row, s), rows: now, row })
  }
  return { listed, fresh, sisters }
}

function test() {
  seed = 20261101
  const { listed, fresh, sisters } = sets(['2026-11'], '2026-10', 3)
  type Fn = (c: Case) => string
  const codes = new Map<Row[], Set<string>>()
  const has = (c: Case) => { let s = codes.get(c.rows); if (!s) codes.set(c.rows, (s = new Set(c.rows.map(r => norm(r.batch))))); return s.has(norm(c.pack.batches[0])) }
  const memo = new Map<Row, string>()
  const folded = (r: Row) => { let f = memo.get(r); if (f === undefined) memo.set(r, (f = fold(r.batch))); return f }
  const near1 = (c: Case) => { const a = fold(c.pack.batches[0]); return c.rows.some(r => edits(a, folded(r)) <= 1) }
  const methods: Record<string, Fn> = {
    'exact lookup of the batch': c => (has(c) ? 'MATCH' : 'NOT_LISTED'),
    'one-character fuzzy batch': c => (near1(c) ? 'MATCH' : 'NOT_LISTED'),
    'ours: batch, expiry, maker, product': c => decide(c.pack, c.rows).answer,
  }
  const pct = (n: number, d: number) => +(100 * n / d).toFixed(1)
  const out: Record<string, unknown> = {
    note: 'Real November 2026 codes, simulated reading errors, 3 draws per pack. Not a photo test. Second run: the first (match_results_run1.json) had a NEAR limit the tuning loop never set; it was then set on Sep and Oct only.',
    packs: { listed: listed.length, not_listed: fresh.length, one_character_away: sisters.length }, methods: {},
  }
  for (const [name, fn] of Object.entries(methods)) {
    const done = new Map([listed, fresh, sisters].map(l => [l, l.map(fn)]))
    const n = (l: Case[], a: string) => done.get(l)!.filter(x => x === a).length
    const tp = n(listed, 'MATCH'), fp = n(fresh, 'MATCH')
    ;(out.methods as Record<string, unknown>)[name] = {
      listed_match: pct(tp, listed.length), listed_match_or_near: pct(tp + n(listed, 'NEAR'), listed.length),
      not_listed_false_match: pct(fp, fresh.length), not_listed_near: pct(n(fresh, 'NEAR'), fresh.length),
      one_character_away_false_match: pct(n(sisters, 'MATCH'), sisters.length), match_precision: pct(tp, tp + fp),
    }
  }
  const t = performance.now(); for (let i = 0; i < 200; i++) decide(listed[i].pack, listed[i].rows)
  out.ms_per_lookup = +((performance.now() - t) / 200).toFixed(1)
  out.a_miss = listed.filter(c => decide(c.pack, c.rows).answer === 'NOT_LISTED').slice(0, 3).map(c => ({ listed: c.row.batch, read: c.pack.batches[0], exp: c.pack.exp }))
  writeFileSync(new URL('match_results.json', import.meta.url), JSON.stringify(out, null, 1) + '\n')
  console.log(JSON.stringify(out, null, 1))
}
process.argv[2] === 'learn' ? learn() : test()
