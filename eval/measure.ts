// Every matching measure on simulated packs. Called by: python -m eval.run
//   node eval/measure.ts cases   writes the packs, so Splink scores the same ones
//   node eval/measure.ts score   prints the measures as JSON (reads Splink's scores when they are there)
// Limits come from September and October packs only. The scores are for November.
import { existsSync, readFileSync, writeFileSync } from 'node:fs'
import { all, read, reseed, sets, upTo, type Case } from './cases.ts'
import { fold, norm, rank, size, words, type Row, type Scored } from '../web/src/core/score.ts'
import { decide } from '../web/src/core/verdict.ts'
import { WEIGHTS as W } from '../web/src/core/weights.ts'

const work = new URL('../data/raw/eval/', import.meta.url)
reseed(42)
const tune = sets(['2026-09', '2026-10'], '2026-08', 1), test = sets(['2026-11'], '2026-10', 3)
type Kind = 'listed' | 'fresh' | 'sisters'
const KINDS: Kind[] = ['listed', 'fresh', 'sisters']
const groups = [['tune', tune], ['test', test]] as const

if (process.argv[2] === 'cases') {
  const learn = upTo('2026-08'), text = (r: Row) => ({ id: r.id, norm: norm(r.batch), fold: fold(r.batch), exp: r.exp, maker: words(r.maker), product: words(r.product + ' ' + r.brand), month: r.months[0] })
  const pack = (id: string, c: { batches: string[]; exp: string; text: string }) => ({ id, norm: norm(c.batches[0]), fold: fold(c.batches[0]), exp: c.exp, maker: words(c.text), product: words(c.text), month: '' })
  writeFileSync(new URL('cases.json', work), JSON.stringify({
    rows: all.map(text), learn: learn.filter((_, i) => i % 2 === 0).map((r, i) => pack(`learn|${i}`, read(r))),
    packs: groups.flatMap(([g, s]) => KINDS.flatMap(k => s[k].map((c, i) => ({ ...pack(`${g}|${k}|${i}`, c.pack), upto: c.rows.reduce((m, r) => (r.months[0] > m ? r.months[0] : m), '') })))),
  }))
  process.exit()
}

type Hit = { score: number; right: boolean }
type Set3 = Record<Kind, Hit[]>
const NONE = -99
const pct = (n: number, d: number) => +(100 * n / d).toFixed(1)
const over = (h: Hit[], limit: number) => h.filter(x => x.score >= limit).length
const found = (h: Hit[], limit: number) => h.filter(x => x.right && x.score >= limit).length

/** Lowest limit that keeps wrong alerts on unlisted packs at or under a share. */
function limitFor(s: Set3, share: number) {
  const f = s.fresh.map(x => x.score).sort((a, b) => b - a), k = Math.floor(share * f.length)
  return f[k] === undefined ? NONE + 1 : Math.max(NONE + 1, f[k] + 1e-9)
}
/** Area under the precision and recall curve. An alert that points at the wrong row counts as wrong. */
function prAuc(s: Set3, negatives: Kind[]) {
  const pts = [...s.listed.map(x => [x.score, x.right ? 1 : 0]), ...negatives.flatMap(k => s[k].map(x => [x.score, 0]))].filter(p => p[0] > NONE).sort((a, b) => b[0] - a[0])
  let tp = 0, area = 0, last = 0
  for (let i = 0; i < pts.length;) {
    const at = pts[i][0]
    for (; i < pts.length && pts[i][0] === at; i++) tp += pts[i][1]
    const recall = tp / s.listed.length
    area += (recall - last) * (tp / i); last = recall
  }
  return +area.toFixed(3)
}
const f1 = (tp: number, fp: number, fn: number) => (2 * tp) / (2 * tp + fp + fn || 1)
/** F1 for "listed", and the mean of it with F1 for "not listed". */
function f1s(tp: number, fp: number, pos: number, neg: number) {
  const a = f1(tp, fp, pos - tp), b = f1(neg - fp, pos - tp, fp)
  return { f1: +a.toFixed(3), macro_f1: +((a + b) / 2).toFixed(3) }
}
function bestF1(s: Set3) {
  let best = [0, 0]
  for (const l of new Set(s.listed.map(x => x.score))) if (l > NONE) { const v = f1(found(s.listed, l), over(s.fresh, l), s.listed.length - found(s.listed, l)); if (v > best[0]) best = [v, l] }
  return best[1]
}
function report(a: Set3, b: Set3) {
  const l = limitFor(a, 0.01), m = bestF1(a)
  return {
    pr_auc: prAuc(b, ['fresh']), pr_auc_with_look_alikes: prAuc(b, ['fresh', 'sisters']),
    recall_at_1pct: pct(found(b.listed, l), b.listed.length), false_alerts_there: pct(over(b.fresh, l), b.fresh.length), look_alike_alerts_there: pct(over(b.sisters, l), b.sisters.length),
    ...f1s(found(b.listed, m), over(b.fresh, m), b.listed.length, b.fresh.length),
  }
}
const score = (f: (c: Case) => { score: number; row?: Row }) => (s: Record<Kind, Case[]>) =>
  Object.fromEntries(KINDS.map(k => [k, s[k].map(c => { const h = f(c); return { score: h.score, right: !!h.row && fold(h.row.batch) === fold(c.row.batch) } })])) as Set3

// ours, and ours with one part taken away. Each pack is ranked once.
const seen = new Map<Case, Scored[]>()
const ranked = (c: Case) => { let r = seen.get(c); if (!r) seen.set(c, (r = rank(c.pack, c.rows))); return r }
/** The app's rule for a match: the code agrees, the expiry is not another one, and other fields agree too. */
const rule = (s: Scored, without = '') => {
  if ((s.batch !== 'exact' && s.batch !== 'lookalike') || (without !== 'expiry' && s.exp === 'different')) return false
  const agree = [without !== 'expiry' && s.exp === 'same', without !== 'maker' && s.maker === 'found', without !== 'medicine' && s.product === 'found'].filter(Boolean).length
  return agree >= (size(fold(s.row.batch)) === 'short' ? 2 : 1)
}
const RULE = 100 // rows that pass the rule come before all others
const top = (value: (s: Scored) => number) => score(c => { let b = NONE, row: Row | undefined; for (const s of ranked(c)) { const v = value(s); if (v > b) { b = v; row = s.row } } return { score: b, row } })
const VARIANTS: Record<string, (s: Scored) => number> = {
  'all parts': s => s.total + (rule(s) ? RULE : 0),
  'without the rule, points alone': s => s.total,
  'without word rarity': s => s.total - s.points.product + W.product[s.product] + (rule(s) ? RULE : 0),
  'without expiry': s => s.total - s.points.exp + (rule(s, 'expiry') ? RULE : 0),
  'without maker': s => s.total - s.points.maker + (rule(s, 'maker') ? RULE : 0),
  'without medicine name': s => s.total - s.points.product + (rule(s, 'medicine') ? RULE : 0),
  'batch code only': s => s.total - s.points.exp - s.points.maker - s.points.product,
}
function jaro(a: string, b: string) {
  if (a === b) return 1
  const w = Math.max(0, Math.floor(Math.max(a.length, b.length) / 2) - 1), ua: number[] = [], ub: boolean[] = []
  for (let i = 0; i < a.length; i++) for (let j = Math.max(0, i - w); j <= Math.min(b.length - 1, i + w); j++) if (!ub[j] && a[i] === b[j]) { ub[j] = true; ua.push(i); break }
  if (!ua.length) return 0
  let t = 0, k = 0
  for (let j = 0; j < b.length; j++) if (ub[j]) { if (a[ua[k]] !== b[j]) t++; k++ }
  const m = ua.length, d = (m / a.length + m / b.length + (m - t / 2) / m) / 3
  let p = 0; while (p < 4 && a[p] === b[p]) p++
  return d + p * 0.1 * (1 - d)
}
const memo = new Map<Row, string>(), code = (r: Row) => { let n = memo.get(r); if (n === undefined) memo.set(r, (n = norm(r.batch))); return n }
const byCode = new Map<Row[], Map<string, Row>>()
const exact = (c: Case) => { let m = byCode.get(c.rows); if (!m) byCode.set(c.rows, (m = new Map(c.rows.map(r => [code(r), r])))); const row = m.get(norm(c.pack.batches[0])); return { score: row ? 1 : NONE, row } }
const jw = (c: Case) => { const a = norm(c.pack.batches[0]); let b = NONE, row: Row | undefined; for (const r of c.rows) { const v = jaro(a, code(r)); if (v > b) { b = v; row = r } } return { score: b, row } }

const out: Record<string, unknown> = { packs: Object.fromEntries(groups.map(([g, s]) => [g, Object.fromEntries(KINDS.map(k => [k, s[k].length]))])) }
const alone = VARIANTS['without the rule, points alone'], oursTune = top(VARIANTS['all parts'])(tune), ours = top(VARIANTS['all parts'])(test)
const methods: Record<string, unknown> = {
  'exact batch code': report(score(exact)(tune), score(exact)(test)),
  'Jaro-Winkler on the batch code': report(score(jw)(tune), score(jw)(test)),
}
const splink = new URL('splink_scores.json', work)
if (existsSync(splink)) {
  const file: Record<string, Record<string, [number, string]>> = JSON.parse(readFileSync(splink, 'utf8')), row = new Map(all.map(r => [r.id, r]))
  const of = (s: Record<string, [number, string]>, g: string, set: Record<Kind, Case[]>) => Object.fromEntries(KINDS.map(k => [k, set[k].map((c, i) => { const h = s[`${g}|${k}|${i}`]; return { score: h?.[0] ?? NONE, right: !!h && fold(row.get(h[1])!.batch) === fold(c.row.batch) } })])) as Set3
  methods['Splink, points alone'] = report(of(file.alone, 'tune', tune), of(file.alone, 'test', test))
  methods['Splink, with our rule'] = report(of(file.ruled, 'tune', tune), of(file.ruled, 'test', test))
}
methods['ours, points alone'] = report(top(alone)(tune), top(alone)(test))
methods['ours, with our rule'] = report(oursTune, ours)
out.methods = methods
out.curve = [0.5, 1, 2, 5, 10].map(p => { const l = limitFor(ours, p / 100); return { false_alerts: p, recall: pct(found(ours.listed, l), ours.listed.length) } })
out.parts = Object.fromEntries(Object.entries(VARIANTS).map(([n, f]) => { const r = report(top(f)(tune), top(f)(test)); return [n, { recall_at_1pct: r.recall_at_1pct, false_alerts_there: r.false_alerts_there, look_alike_alerts_there: r.look_alike_alerts_there, pr_auc: r.pr_auc }] }))

// what the app itself answers
const answers = (s: Record<Kind, Case[]>) => {
  const a = Object.fromEntries(KINDS.map(k => [k, s[k].map(c => decide(c.pack, c.rows))])) as Record<Kind, ReturnType<typeof decide>[]>
  const n = (k: Kind, x: string) => a[k].filter(v => v.answer === x).length, L = s.listed.length, F = s.fresh.length
  const right = a.listed.filter((v, i) => v.answer === 'MATCH' && fold(v.best!.row.batch) === fold(s.listed[i].row.batch)).length
  return {
    match: pct(n('listed', 'MATCH'), L), match_or_asked: pct(L - n('listed', 'NOT_LISTED') - n('listed', 'UNREAD'), L), match_precision: pct(right, n('listed', 'MATCH') + n('fresh', 'MATCH')),
    unlisted_match: pct(n('fresh', 'MATCH'), F), unlisted_asked: pct(n('fresh', 'NEAR'), F), look_alike_match: pct(n('sisters', 'MATCH'), s.sisters.length),
    match_only: f1s(right, n('fresh', 'MATCH'), L, F), match_or_asked_f1: f1s(L - n('listed', 'NOT_LISTED') - n('listed', 'UNREAD'), n('fresh', 'MATCH') + n('fresh', 'NEAR'), L, F),
  }
}
out.app = answers(test)
out.app_tune = answers(tune)

// makers that were not on any list before November
const key = (r: Row) => words(r.maker)[0] ?? '', old = new Set(upTo('2026-10').map(key))
const part = (is: boolean) => { const l = test.listed.filter(c => key(c.row) && old.has(key(c.row)) === is), a = l.map(c => decide(c.pack, c.rows).answer); return { packs: l.length, match: pct(a.filter(x => x === 'MATCH').length, l.length), match_or_asked: pct(a.filter(x => x === 'MATCH' || x === 'NEAR').length, l.length) } }
out.makers = { new_in_november: part(false), seen_before: part(true) }

// more and more wrong characters
out.noise = [5, 10, 15].map(p => {
  reseed(42 + p)
  const s = sets(['2026-11'], '2026-10', 1, p / 100), a = answers(s), e = score(exact)(s)
  return { wrong_characters: p, packs: s.listed.length, exact_code: pct(found(e.listed, 0), s.listed.length), match: a.match, match_or_asked: a.match_or_asked, unlisted_match: a.unlisted_match, unlisted_asked: a.unlisted_asked }
})

// do the points mean what they say? Two numbers turn points into a chance, set on Sep and Oct.
const plainTune = top(alone)(tune), plainNov = top(alone)(test)
const flat = (s: Set3) => [...s.listed, ...s.fresh].filter(x => x.score > NONE), chance = (x: number, [a, b]: number[]) => 1 / (1 + Math.exp(-(a * x + b)))
const ab = [0.1, 0], data = flat(plainTune)
for (let i = 0; i < 6000; i++) { let ga = 0, gb = 0; for (const x of data) { const e = chance(x.score, ab) - +x.right; ga += e * x.score / 10; gb += e } ab[0] -= 0.02 * ga / data.length; ab[1] -= 0.2 * gb / data.length }
const seenNov = flat(plainNov), bins = Array.from({ length: 10 }, () => [0, 0, 0])
let brier = 0
for (const x of seenNov) { const p = chance(x.score, ab), b = bins[Math.min(9, Math.floor(p * 10))]; b[0]++; b[1] += p; b[2] += +x.right; brier += (p - +x.right) ** 2 }
out.calibration = {
  packs: seenNov.length, ece: +(bins.reduce((t, [n, p, r]) => t + Math.abs(p - r), 0) / seenNov.length).toFixed(3), brier: +(brier / seenNov.length).toFixed(3),
  bins: bins.map(([n, p, r], i) => ({ from: i / 10, packs: n, said: n ? +(p / n).toFixed(2) : null, was: n ? +(r / n).toFixed(2) : null })),
}
console.log(JSON.stringify(out, null, 1))
