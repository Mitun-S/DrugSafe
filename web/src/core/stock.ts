// A shop's stock file, from any billing software: find the columns, clean each line, check it against the list.
import { fold, norm, type Pack, type Row, type Scored } from './score.ts'
import { decide, type Answer } from './verdict.ts'

export const MAX_BYTES = 5e6, MAX_LINES = 50_000
const MAX_CELL = 200, MAX_COLS = 60, MAX_OPEN = 80e6
export type Field = 'batch' | 'exp' | 'name' | 'maker' | 'qty' | 'price' | 'from'
export type Columns = Record<Field, number> // -1 when the file has no such column
export type Sheet = { head: string[]; rows: string[][]; cols: Columns }
export type StockLine = { n: number; name: string; batch: string; exp: string; maker: string; qty: number; price: number; from: string }
export type Checked = { line: StockLine; answer: Answer; best: Scored | null }
/** Problems are codes. The screen has the words for them in each language. */
export class StockError extends Error {}

/** Quoted cells, any of the usual separators, any line ending. */
export function parseCsv(text: string): string[][] {
  text = text.replace(/^\uFEFF/, '')
  const first = text.slice(0, 5000).split(/\r?\n/).find(l => l.trim()) ?? ''
  const sep = [',', ';', '\t', '|'].map(c => [c, first.split(c).length] as const).sort((a, b) => b[1] - a[1])[0][0]
  const out: string[][] = []
  let row: string[] = [], cell = '', quoted = false
  const endCell = () => { row.push(cell.trim().slice(0, MAX_CELL)); cell = '' }
  const endRow = () => { endCell(); if (row.some(Boolean)) out.push(row.slice(0, MAX_COLS)); row = []; if (out.length > MAX_LINES + 50) throw new StockError('TOO_LONG') }
  for (let i = 0; i < text.length; i++) {
    const c = text[i]
    if (quoted) { if (c !== '"') cell += c; else if (text[i + 1] === '"') { cell += '"'; i++ } else quoted = false }
    else if (c === '"' && !cell.trim()) { quoted = true; cell = '' }
    else if (c === sep) endCell()
    else if (c === '\n' || (c === '\r' && text[i + 1] !== '\n')) endRow()
    else if (c !== '\r') cell += c
  }
  if (cell || row.length) endRow()
  return out
}

/** Only what a stock sheet needs from an .xlsx: the first sheet, its text and numbers. Formulas are never run; their last saved value is read. */
export async function parseXlsx(raw: Uint8Array): Promise<string[][]> {
  const view = new DataView(raw.buffer, raw.byteOffset, raw.byteLength), utf = new TextDecoder()
  let end = raw.length - 22
  while (end >= 0 && view.getUint32(end, true) !== 0x06054b50) end--
  if (end < 0) throw new StockError('BAD_FILE')
  const files = new Map<string, { at: number; size: number; how: number }>()
  for (let i = 0, at = view.getUint32(end + 16, true); i < view.getUint16(end + 10, true); i++) {
    if (view.getUint32(at, true) !== 0x02014b50) throw new StockError('BAD_FILE')
    const n = view.getUint16(at + 28, true)
    files.set(utf.decode(raw.subarray(at + 46, at + 46 + n)), { how: view.getUint16(at + 10, true), size: view.getUint32(at + 20, true), at: view.getUint32(at + 42, true) })
    at += 46 + n + view.getUint16(at + 30, true) + view.getUint16(at + 32, true)
  }
  let opened = 0
  const read = async (name: string) => {
    const f = files.get(name)
    if (!f) return ''
    const from = f.at + 30 + view.getUint16(f.at + 26, true) + view.getUint16(f.at + 28, true), part = raw.slice(from, from + f.size)
    if (f.how === 0) return utf.decode(part)
    const r = new Blob([part]).stream().pipeThrough(new DecompressionStream('deflate-raw')).getReader(), many: Uint8Array[] = []
    for (let c = await r.read(); !c.done; c = await r.read()) { // a small file can hold gigabytes: stop early
      if ((opened += c.value.length) > MAX_OPEN) { await r.cancel(); throw new StockError('TOO_BIG') }
      many.push(c.value)
    }
    return new Blob(many as BlobPart[]).text()
  }
  const book = await read('xl/workbook.xml'), links = await read('xl/_rels/workbook.xml.rels')
  const id = /<sheet\b[^>]*?r:id="([^"]+)"/.exec(book)?.[1], link = [...links.matchAll(/<Relationship\b[^>]*>/g)].map(m => m[0]).find(t => t.includes(`Id="${id}"`))
  const target = /Target="([^"]+)"/.exec(link ?? '')?.[1] ?? 'worksheets/sheet1.xml'
  const say = (s: string) => s.replace(/&(lt|gt|quot|apos|amp|#\d+|#x[\da-f]+);/gi, (_, e: string) => ({ lt: '<', gt: '>', quot: '"', apos: "'", amp: '&' })[e] ?? String.fromCodePoint(Math.min(0x10ffff, e[1] === 'x' ? parseInt(e.slice(2), 16) : +e.slice(1))))
  const texts = (x: string) => say([...x.matchAll(/<t\b[^>]*?>([\s\S]*?)<\/t>/g)].map(m => m[1]).join(''))
  const shared = [...(await read('xl/sharedStrings.xml')).matchAll(/<si>([\s\S]*?)<\/si>/g)].map(m => texts(m[1]))
  const sheet = await read(target.startsWith('/') ? target.slice(1) : 'xl/' + target)
  if (!sheet) throw new StockError('BAD_FILE')
  const out: string[][] = []
  for (const r of sheet.matchAll(/<row\b[^>]*>([\s\S]*?)<\/row>/g)) {
    const row: string[] = []
    for (const c of r[1].matchAll(/<c\b([^>]*?)(?:\/>|>([\s\S]*?)<\/c>)/g)) {
      const ref = /\br="([A-Z]+)\d+"/.exec(c[1])?.[1], kind = /\bt="(\w+)"/.exec(c[1])?.[1], v = /<v\b[^>]*>([\s\S]*?)<\/v>/.exec(c[2] ?? '')?.[1] ?? ''
      const at = ref ? [...ref].reduce((n, l) => n * 26 + l.charCodeAt(0) - 64, 0) - 1 : row.length
      if (at < MAX_COLS) row[at] = (kind === 's' ? shared[+v] ?? '' : kind === 'inlineStr' ? texts(c[2] ?? '') : say(v)).trim().slice(0, MAX_CELL)
    }
    const full = Array.from(row, x => x ?? '')
    if (full.some(Boolean)) out.push(full)
    if (out.length > MAX_LINES + 50) throw new StockError('TOO_LONG')
  }
  return out
}

const MON = 'jan feb mar apr may jun jul aug sep oct nov dec'.split(' ')
/** Expiry in any of the forms billing software prints, as YYYY-MM. Empty when it is not a clear date. */
export function month(s: string): string {
  const t = s.trim().toLowerCase(), ok = (y: number, m: number) => { if (y < 100) y += 2000; return m >= 1 && m <= 12 && y >= 2015 && y < 2045 ? `${y}-${String(m).padStart(2, '0')}` : '' }
  let m = /^(\d{4})[-/.](\d{1,2})(?:[-/.]\d{1,2})?(?:[ t].*)?$/.exec(t)
  if (m) return ok(+m[1], +m[2])
  m = /^(?:\d{1,2}[-/. ]+)?([a-z]{3})[a-z]*[-/. ,']*(\d{4}|\d{2})$/.exec(t)
  if (m) return ok(+m[2], MON.indexOf(m[1]) + 1)
  m = /^(\d{1,2})[-/. ]+(\d{1,2})[-/. ]+(\d{4}|\d{2})(?: .*)?$/.exec(t)
  if (m) return +m[2] > 12 ? ok(+m[3], +m[1]) : ok(+m[3], +m[2]) // day first, as Indian bills print it
  m = /^(\d{1,2})[-/. ]+(\d{4}|\d{2})$/.exec(t)
  if (m) return ok(+m[2], +m[1])
  if (/^\d{5}(\.\d+)?$/.test(t)) { const d = new Date(Date.UTC(1899, 11, 30) + Math.floor(+t) * 864e5); return ok(d.getUTCFullYear(), d.getUTCMonth() + 1) } // Excel's day number
  return ''
}

const NAMES: [Field, RegExp][] = [
  ['batch', /\bb(atch|\.)?\s*(no|num|number|code)?\b\.?$|^batch|\blot\b/], ['exp', /exp|use before|validity/], ['maker', /mfr|mfg|manufact|maker|company|\bmake\b|brand owner/],
  ['name', /item|product|medicine|drug|description|particular|^name|\bname$/], ['qty', /qty|quantity|stock|balance|units|\bpcs\b/], ['price', /mrp|price|rate|cost/], ['from', /supplier|vendor|distribut|party|bought/],
]
const codeLike = (s: string) => !/[A-Z]{5}/i.test(s) && /^[A-Z0-9][A-Z0-9 \-/.]{2,17}$/i.test(s) && /\d/.test(s) && !month(s) && !/^\d+\.\d+$/.test(s)

/** Find the header line and what each column holds: by its name first, then by what is in it. */
export function readTable(table: string[][]): Sheet {
  const score = (r: string[]) => new Set(r.flatMap(c => NAMES.filter(([, re]) => c.length < 40 && re.test(c.toLowerCase())).slice(0, 1).map(([f]) => f))).size
  const top = table.slice(0, 15).map(score), best = Math.max(0, ...top), at = best >= 2 ? top.indexOf(best) : -1
  const wide = Math.max(0, ...table.slice(0, 200).map(r => r.length)), rows = table.slice(at + 1)
  const head = Array.from({ length: wide }, (_, i) => (at >= 0 && table[at][i]) || `#${i + 1}`)
  const cols: Columns = { batch: -1, exp: -1, name: -1, maker: -1, qty: -1, price: -1, from: -1 }, used = new Set<number>()
  const take = (f: Field, i: number) => { if (i >= 0 && cols[f] < 0 && !used.has(i)) { cols[f] = i; used.add(i) } }
  if (at >= 0) for (const [f, re] of NAMES) take(f, head.findIndex((h, i) => !used.has(i) && !(f === 'maker' && /date|dt\b/.test(h.toLowerCase())) && re.test(h.toLowerCase())))
  const some = rows.slice(0, 200), share = (i: number, is: (s: string) => boolean) => { const v = some.map(r => r[i] ?? '').filter(Boolean); return v.length ? v.filter(is).length / v.length : 0 }
  const free = () => head.map((_, i) => i).filter(i => !used.has(i)), top1 = (is: (s: string) => boolean, min: number) => free().map(i => [i, share(i, is)] as const).filter(([, s]) => s >= min).sort((a, b) => b[1] - a[1])[0]?.[0] ?? -1
  if (cols.exp < 0) take('exp', top1(s => !!month(s) && !/^\d{5}$/.test(s), 0.7))
  if (cols.batch < 0) take('batch', top1(s => codeLike(s) && (/[a-z]/i.test(s) || s.length > 5), 0.6))
  if (cols.name < 0) take('name', top1(s => /[a-z]{4}/i.test(s) && s.length > 8, 0.6))
  return { head, rows, cols }
}

export async function openStock(raw: Uint8Array): Promise<Sheet> {
  if (raw.length > MAX_BYTES) throw new StockError('TOO_BIG')
  if (raw[0] === 0xd0 && raw[1] === 0xcf) throw new StockError('OLD_EXCEL')
  if (raw[0] === 0x25 && raw[1] === 0x50) throw new StockError('PDF')
  let table: string[][]
  if (raw[0] === 0x50 && raw[1] === 0x4b) table = await parseXlsx(raw).catch(e => { throw e instanceof StockError ? e : new StockError('BAD_FILE') })
  else {
    const wide = raw[0] === 0xff && raw[1] === 0xfe
    if (!wide && raw.subarray(0, 4000).includes(0)) throw new StockError('BAD_FILE')
    let text: string
    try { text = new TextDecoder(wide ? 'utf-16le' : 'utf-8', { fatal: true }).decode(raw) } catch { text = new TextDecoder('windows-1252').decode(raw) }
    table = parseCsv(text)
  }
  const sheet = readTable(table)
  if (sheet.rows.length > MAX_LINES) throw new StockError('TOO_LONG')
  if (!sheet.rows.length) throw new StockError('EMPTY')
  return sheet
}

const count = (s = '') => { const n = parseFloat(s.replace(/[₹,\s]|rs\.?/gi, '')); return Number.isFinite(n) && n >= 0 && n < 1e7 ? n : 0 }
export function stockLines({ rows, cols }: Sheet): StockLine[] {
  const of = (r: string[], f: Field) => (cols[f] < 0 ? '' : r[cols[f]] ?? '')
  return rows.map((r, i) => ({ n: i + 1, name: of(r, 'name'), batch: of(r, 'batch').toUpperCase().slice(0, 40), exp: month(of(r, 'exp')), maker: of(r, 'maker'), qty: count(of(r, 'qty')), price: count(of(r, 'price')), from: of(r, 'from') }))
    .filter(l => l.name || l.batch)
}

export const asPack = (l: StockLine): Pack => ({ batches: [l.batch], exp: l.exp, text: `${l.name} ${l.maker}` })
export function checkLine(line: StockLine, rows: Row[]): Checked {
  if (!norm(line.batch) || !fold(line.batch)) return { line, answer: 'UNREAD', best: null }
  const { answer, best } = decide(asPack(line), rows)
  return { line, answer, best }
}
