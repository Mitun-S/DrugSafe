// Matching: how strongly does what we read on a pack agree with each listed row?
// Each field adds log2(m/u): how often it agrees on true pairs against chance pairs.
import { plain } from './salts.ts'
import { WEIGHTS } from './weights.ts'

export type Row = {
  id: string; batch: string; product: string; brand: string; maker: string; mfg: string; exp: string
  reason: string; group: string; kind: 'N' | 'S' | 'U'; months: string[]; lab: string
}
/** What the camera or the person gives us. Empty means not read. */
export type Pack = { batches: string[]; exp: string; text: string }
export type BatchLevel = 'exact' | 'lookalike' | 'one' | 'two' | 'none'
export type DateLevel = 'same' | 'digit' | 'different' | 'missing'
export type TextLevel = 'found' | 'not_found' | 'missing'
export type Scored = {
  row: Row; read: string; total: number
  /** Points from each field but the batch. A rare medicine name counts for more than a common one. */
  points: { exp: number; maker: number; product: number }
  batch: BatchLevel; exp: DateLevel; maker: TextLevel; product: TextLevel
  /** Picture check: log chance of the listed code against the reader's own guess. */
  margin?: number
}
export type Weights = {
  batch: Record<'short' | 'mid' | 'long', Record<Exclude<BatchLevel, 'none'>, number>>
  exp: Record<DateLevel, number>; maker: Record<TextLevel, number>; product: Record<TextLevel, number>
  match: number; near: number
  /** Points for the common words, learned from how many listed medicines carry them. */
  common?: Record<string, number>
}

/** Capitals and digits only. Leading zeros go: the official portal drops them itself. */
export const norm = (s: string) => s.toUpperCase().replace(/[^A-Z0-9]/g, '').replace(/^0+(?=.)/, '')
const LOOK: Record<string, string> = { O: '0', Q: '0', D: '0', I: '1', L: '1', S: '5', B: '8', Z: '2', G: '6' }
/** Letters that printers and cameras confuse with digits become that digit. */
export const fold = (s: string) =>
  s.toUpperCase().replace(/[^A-Z0-9]/g, '').replace(/[OQDILSBZG]/g, c => LOOK[c]).replace(/^0+(?=.)/, '')

/** Which characters a code holds, as bits. */
function kinds(s: string): number {
  let m = 0
  for (let i = 0; i < s.length; i++) {
    const c = s.charCodeAt(i)
    m |= 1 << ((c < 58 ? c - 48 : (c | 32) - 87) & 31)
  }
  return m
}
const moreThanTwo = (m: number) => { m &= m - 1; m &= m - 1; return m !== 0 }
const grid = [new Uint8Array(256), new Uint8Array(256)]

/** Edit distance, or 3 when it is more than 2. Most pairs leave early: every kind of character
 *  that only one side holds costs at least one edit. */
export function edits(a: string, b: string): number {
  if (Math.abs(a.length - b.length) > 2 || b.length > 254) return 3
  const ka = kinds(a), kb = kinds(b)
  if (moreThanTwo(ka & ~kb) || moreThanTwo(kb & ~ka)) return 3
  let [prev, cur] = grid
  for (let j = 0; j <= b.length; j++) prev[j] = j
  for (let i = 1; i <= a.length; i++) {
    cur[0] = i
    let low = i
    const c = a.charCodeAt(i - 1)
    for (let j = 1; j <= b.length; j++) {
      const v = Math.min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (c === b.charCodeAt(j - 1) ? 0 : 1))
      cur[j] = v
      if (v < low) low = v
    }
    if (low > 2) return 3
    const t = prev; prev = cur; cur = t
  }
  return Math.min(prev[b.length], 3)
}

export const size = (folded: string) => (folded.length <= 4 ? 'short' : folded.length <= 6 ? 'mid' : 'long')

type Code = { norm: string; fold: string }
const code = (s: string): Code => ({ norm: norm(s), fold: fold(s) })
export const batchLevel = (read: string, listed: string) => codeLevel(code(read), code(listed))

function codeLevel(r: Code, l: Code, photo = false): BatchLevel {
  if (!r.norm || !l.norm) return 'none'
  if (r.norm === l.norm) return 'exact'
  const a = r.fold, b = l.fold
  if (a === b) return 'lookalike'
  // one change in four characters says nothing, unless a photo can settle it
  if (size(b) === 'short') return photo && b.length > 2 && edits(a, b) === 1 ? 'one' : 'none'
  const d = edits(a, b)
  return d === 1 ? 'one' : d === 2 && size(b) === 'long' ? 'two' : 'none'
}

export function dateLevel(read: string, listed: string): DateLevel {
  if (!read || !listed) return 'missing'
  if (read === listed) return 'same'
  let off = 0
  for (let i = 0; i < 7; i++) if (read[i] !== listed[i]) off++
  return off === 1 ? 'digit' : 'different'
}

const COMMON = new Set(('tablet tablets capsule capsules injection syrup suspension solution oral sodium hydrochloride acid ' +
  'with and for the usp prolonged release gastro resistant dispersible film coated drops cream ointment gel powder infusion ' +
  'phosphate sulphate maleate citrate water sterile limited private pharma pharmaceutical pharmaceuticals pharmaceutials ' +
  'healthcare laboratories labs lifesciences life sciences health care drugs industries india biotech under investigation ' +
  'mentioned not applicable company products remedies medicines manufacturer manufactured').split(' '))

/** The words that tell one maker or product from another. */
export const words = (s: string) =>
  [...new Set(plain(s).filter(w => w.length >= 4 && !COMMON.has(w)))]

/** Bills cut long names short, so the start of a word counts as the word. */
const sameWord = (p: string, w: string) => p === w || (p.length >= 5 && w.startsWith(p)) || (w.length >= 5 && edits(p, w) <= (w.length >= 8 ? 2 : 1))
function agreeing(listed: string[], pack: string[]): { level: TextLevel; hits: string[] } {
  if (!listed.length || !pack.length) return { level: 'missing', hits: [] }
  const hits = listed.filter(w => pack.some(p => sameWord(p, w)))
  return { level: hits.length >= Math.max(1, Math.ceil(listed.length / 2)) ? 'found' : 'not_found', hits }
}

const cache = new WeakMap<Row, { code: Code; maker: string[]; product: string[] }>()
function rowWords(r: Row) {
  let w = cache.get(r)
  if (!w) cache.set(r, (w = { code: code(r.batch), maker: words(r.maker), product: words(r.product + ' ' + r.brand) }))
  return w
}

export function compare(pack: Pack, packWords: string[], row: Row, w: Weights = WEIGHTS, codes = pack.batches.map(code), photo = false): Scored | null {
  let batch: BatchLevel = 'none', read = '', best = -Infinity
  const rw = rowWords(row), key = size(rw.code.fold)
  codes.forEach((c, i) => {
    const level = codeLevel(c, rw.code, photo)
    if (level !== 'none' && w.batch[key][level] > best) { best = w.batch[key][level]; batch = level; read = pack.batches[i] }
  })
  if (batch === 'none') return null
  const exp = dateLevel(pack.exp, row.exp)
  const maker = agreeing(rw.maker, packWords).level, { level: product, hits } = agreeing(rw.product, packWords)
  const name = product === 'found' && w.common ? Math.max(...hits.map(h => w.common![h] ?? w.product.found)) : w.product[product]
  const points = { exp: w.exp[exp], maker: w.maker[maker], product: name }
  return { row, read, batch, exp, maker, product, points, total: best + points.exp + points.maker + points.product }
}

/** Every row is scored. Best first. */
export function rank(pack: Pack, rows: Row[], w: Weights = WEIGHTS, photo = false): Scored[] {
  const pw = words(pack.text), codes = pack.batches.map(code)
  const out: Scored[] = []
  for (const r of rows) {
    const s = compare(pack, pw, r, w, codes, photo)
    if (s) out.push(s)
  }
  return out.sort((a, b) => b.total - a.total)
}

/** Positions in the listed code that differ from what was read, for the "is this a 3 or an 8?" question.
 *  O read as 0 is left out when something else differs too. */
export function differing(read: string, listed: string): number[] {
  const real = places(read, listed, c => LOOK[c] ?? c)
  return real.length ? real : places(read, listed, c => c)
}
function places(read: string, listed: string, as: (c: string) => string): number[] {
  const strip = (s: string) => [...s.toUpperCase()].map((c, i) => [as(c), i] as const).filter(([c]) => /[A-Z0-9]/.test(c))
  const a = strip(read), b = strip(listed)
  const d = Array.from({ length: a.length + 1 }, (_, i) => Array.from({ length: b.length + 1 }, (_, j) => (i ? (j ? 0 : i) : j)))
  for (let i = 1; i <= a.length; i++) for (let j = 1; j <= b.length; j++)
    d[i][j] = Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + (a[i - 1][0] === b[j - 1][0] ? 0 : 1))
  const out: number[] = []
  for (let i = a.length, j = b.length; j > 0;) {
    if (i && d[i][j] === d[i - 1][j - 1] + (a[i - 1][0] === b[j - 1][0] ? 0 : 1)) {
      if (a[i - 1][0] !== b[j - 1][0]) out.unshift(b[j - 1][1])
      i--; j--
    } else if (d[i][j] === d[i][j - 1] + 1) { out.unshift(b[j - 1][1]); j-- } else i--
  }
  return out
}
