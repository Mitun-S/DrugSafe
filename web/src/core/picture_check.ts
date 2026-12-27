// The picture check. A text reader gives one best guess. Here we go back to its probability
// table and ask how likely the photo is to say one particular listed code.
import { LETTERS } from './letters.ts'
import type { Spot } from './fields.ts'

const N = LETTERS.length
const INDEX = new Map(LETTERS.map((c, i) => [c, i]))
const add = (a: number, b: number) => (a === -Infinity ? b : b === -Infinity ? a : Math.max(a, b) + Math.log1p(Math.exp(-Math.abs(a - b))))

/** Log chance that steps from..to spell `code`, over every way of spacing it out (CTC forward pass). */
export function spells(table: Float32Array, from: number, to: number, code: string): number {
  const seq = [0]
  for (const c of code) { const k = INDEX.get(c); if (k === undefined) return -Infinity; seq.push(k, 0) }
  let prev = new Array<number>(seq.length).fill(-Infinity)
  for (let t = from; t <= to; t++) {
    const p = (k: number) => Math.log(table[t * N + k] + 1e-7)
    const cur = new Array<number>(seq.length).fill(-Infinity)
    for (let s = 0; s < seq.length; s++) {
      let v = t === from ? (s < 2 ? 0 : -Infinity) : prev[s]
      if (t > from && s) v = add(v, prev[s - 1])
      if (t > from && s > 1 && seq[s] && seq[s] !== seq[s - 2]) v = add(v, prev[s - 2])
      cur[s] = v + p(seq[s])
    }
    prev = cur
  }
  return add(prev[seq.length - 1], prev[seq.length - 2])
}

/** How much less likely the listed code is than the reader's own guess. 0 is equal, -2.3 is ten times less. */
export function margin(spot: Spot, listed: string): number {
  const { line } = spot, L = line.letters
  const from = spot.from ? Math.min(L[spot.from].from, L[spot.from - 1].to + 1) : 0
  const to = spot.to < L.length - 1 ? Math.max(L[spot.to].to, L[spot.to + 1].from - 1) : line.steps - 1
  const read = L.slice(spot.from, spot.to + 1).map(l => l.c).join('')
  const up = listed.toUpperCase().trim(), bare = up.replace(/[^A-Z0-9]/g, '')
  const best = Math.max(...[...new Set([up, bare, up.replace(/\s/g, ''), respell(bare, read)])].map(c => spells(line.table, from, to, c)))
  return best - spells(line.table, from, to, read)
}

/** The listed letters with the dashes the pack shows, when the lengths agree. */
function respell(bare: string, read: string) {
  let i = 0
  const out = [...read].map(c => (/[A-Za-z0-9]/.test(c) ? bare[i++] ?? '' : c)).join('')
  return i === bare.length ? out : bare
}
