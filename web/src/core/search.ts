// Look up the whole list as the person types: batch first, then medicine, brand and maker.
import { fold, norm, type Row } from './score.ts'

const cache = new WeakMap<Row, { code: string; look: string; words: string }>()
const keys = (r: Row) => {
  let k = cache.get(r)
  if (!k) cache.set(r, (k = { code: norm(r.batch), look: fold(r.batch), words: ` ${r.product} ${r.brand} ${r.maker}`.toLowerCase().replace(/[^a-z0-9]+/g, ' ') }))
  return k
}
/** Best first: the same code, then codes that start with it, then codes that hold it, then names. Newest listing first within each. */
export function search(rows: Row[], q: string): Row[] {
  const code = norm(q), look = fold(q), words = q.toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim().split(' ').filter(Boolean)
  if (code.length < 2) return []
  const digits = /\d/.test(q), out: { r: Row; at: number }[] = []
  for (const r of rows) {
    const k = keys(r)
    const at = k.code === code ? 0 : k.look === look ? 1 : digits && code.length > 2 && k.code.startsWith(code) ? 2 : digits && code.length > 2 && k.code.includes(code) ? 3
      : words.length && words.every(w => k.words.includes(' ' + w)) ? 4 : 9
    if (at < 9) out.push({ r, at })
  }
  return out.sort((a, b) => a.at - b.at || b.r.months.at(-1)!.localeCompare(a.r.months.at(-1)!)).map(o => o.r)
}
