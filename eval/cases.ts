// Test packs made from real listed codes, makers and products. The reading errors are simulated.
// Used by match.ts and measure.ts, so both score the same kind of pack.
import { readFileSync, readdirSync } from 'node:fs'
import { fold, norm, type Pack, type Row } from '../web/src/core/score.ts'
import { merge } from '../web/src/core/pack.ts'

const dir = new URL('../web/public/ledger/', import.meta.url)
export const all = merge(readdirSync(dir).filter(f => /^(base|update)-/.test(f)).map(f => JSON.parse(readFileSync(new URL(f, dir), 'utf8')))).rows
let seed = 1
export const reseed = (n: number) => { seed = n }
export const rnd = () => { seed = (seed + 0x6d2b79f5) | 0; let t = Math.imul(seed ^ (seed >>> 15), 1 | seed); t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t; return ((t ^ (t >>> 14)) >>> 0) / 4294967296 }
export const pick = <T,>(a: ArrayLike<T>) => a[Math.floor(rnd() * a.length)]
const LOOKS: Record<string, string> = { O: '0', 0: 'O8', I: '1', 1: 'I7L', L: '1', S: '5', 5: 'S6', B: '8', 8: 'B3', Z: '2', 2: 'Z', G: '6', 6: 'G5', 3: '8', 7: '1' }

/** Reading errors: about 3 in 100 characters on clear print, 8 in 100 on worn print. */
export function misread(s: string, rate: number) {
  return [...s].map(c => {
    if (rnd() > rate) return c
    const r = rnd()
    if (r < 0.65 && LOOKS[c.toUpperCase()]) return pick(LOOKS[c.toUpperCase()])
    return r < 0.85 ? pick('ABCDEFGHJKLMNPRSTUVWXYZ0123456789') : r < 0.95 ? '' : c + pick('1I0')
  }).join('')
}
export function read(row: Row, code = row.batch, noise = 0): Pack {
  const rate = noise || (rnd() < 0.7 ? 0.03 : 0.08)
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
export const upTo = (m: string) => all.filter(r => r.months[0] <= m)
export const firstIn = (...m: string[]) => all.filter(r => m.includes(r.months[0]))

export type Case = { pack: Pack; rows: Row[]; row: Row }
export function sets(months: string[], before: string, draws = 1, noise = 0) {
  const old = upTo(before), now = upTo(months.at(-1)!), packs = firstIn(...months)
  const taken = new Set(now.map(r => fold(r.batch)))
  const known = (r: Row) => old.some(o => norm(o.batch) === norm(r.batch) && o.maker.slice(0, 5).toLowerCase() === r.maker.slice(0, 5).toLowerCase())
  const listed: Case[] = [], fresh: Case[] = [], sisters: Case[] = []
  for (let d = 0; d < draws; d++) for (const row of packs) {
    const pack = read(row, row.batch, noise)
    listed.push({ pack, rows: now, row })
    if (!known(row)) fresh.push({ pack, rows: old, row }) // the same pack, before the update that lists it
    const s = sister(row, taken)
    if (s) sisters.push({ pack: read(row, s, noise), rows: now, row })
  }
  return { listed, fresh, sisters }
}
