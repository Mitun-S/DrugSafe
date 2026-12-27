// The last checked stock file, kept on this phone and checked again whenever the list changes.
import type { Ban } from './core/bans.ts'
import type { Ledger } from './core/pack.ts'
import type { Row } from './core/score.ts'
import type { Checked, Columns, Sheet, StockLine } from './core/stock.ts'
import type { Found } from './stockworker.ts'
import { kv, shelf, type Entry } from './store.ts'

export type Audit = Found & {
  file: string; sample: boolean; month: string; seconds: number
  /** What the person said about a line: the listed row it is, or is not. */
  said: Record<number, { row: string; same: boolean }>
  /** Lines that only the newest list names. */
  fresh: number[]
}
type Job = { raw?: Uint8Array; sheet?: Sheet; cols?: Columns; lines?: StockLine[] }
export function check(job: Job, ledger: Ledger, bans: Ban[], on: { sheet?: (s: Sheet) => void; part?: (p: number) => void } = {}): Promise<Found & { seconds: number }> {
  const worker = new Worker(new URL('./stockworker.ts', import.meta.url), { type: 'module' }), t = performance.now()
  return new Promise<Found & { seconds: number }>((ok, no) => {
    worker.onmessage = ({ data }) => {
      if (data.sheet) on.sheet?.(data.sheet)
      if (data.part) on.part?.(data.part)
      if (data.done) ok({ ...data.done, seconds: (performance.now() - t) / 1000 })
      if (data.error) no(new Error(data.error))
    }
    worker.onerror = () => no(new Error('BAD_FILE'))
    worker.postMessage({ ...job, rows: ledger.rows, bans })
  }).finally(() => worker.terminate())
}
/** Keep what the person already said about a line. */
export const withAnswers = (flagged: Checked[], said: Audit['said']): Checked[] => flagged.flatMap(c => {
  const s = said[c.line.n]
  if (!s || c.best?.row.id !== s.row) return [c]
  return s.same ? [{ ...c, answer: 'MATCH' as const }] : []
})
export const saved = () => kv.get<Audit>('audit')
export const keep = (a: Audit | null) => kv.set('audit', a)
export async function again(a: Audit, ledger: Ledger, bans: Ban[]): Promise<Audit> {
  const before = new Set(a.flagged.filter(c => c.answer === 'MATCH' || c.answer === 'NEAR').map(c => c.line.n)), f = await check({ lines: a.lines }, ledger, bans)
  const flagged = withAnswers(f.flagged, a.said), fresh = ledger.month > a.month ? flagged.filter(c => c.answer === 'MATCH' && !before.has(c.line.n)).map(c => c.line.n) : []
  const now = { ...a, ...f, flagged, fresh, month: ledger.month }
  await keep(now)
  return now
}
/** The same batch from two suppliers is two cases: each supplier takes back their own. */
const key = (row: string, from = '') => `${row} ${from}`
/** Open one recall case for each listed batch the person set aside. Pressing twice changes nothing. */
let turn: Promise<unknown> = Promise.resolve() // one save at a time, so five fast taps see each other's work
export const setAside = (items: Checked[], ledger: Ledger, practice: boolean): Promise<void> => { const next = turn.then(() => saveCases(items, ledger, practice)); turn = next.catch(() => {}); return next }
async function saveCases(items: Checked[], ledger: Ledger, practice: boolean): Promise<void> {
  const have = new Set((await shelf.all()).filter(e => e.steps?.aside).map(e => key(e.rowId, e.record?.from))), at = new Date().toISOString()
  let id = Date.now()
  for (const { line, best } of items) {
    const row = best!.row as Row, e: Entry = {
      id: id++, at, name: row.brand || row.product, batch: row.batch, exp: line.exp, text: `${line.name} ${line.maker}`, photo: '', answer: 'MATCH', rowId: row.id, listMonth: ledger.month, checkedTo: ledger.month, steps: { aside: at }, ...(practice ? { practice } : {}),
      record: { held: line.qty ? String(line.qty) : '', sold: '', from: line.from, setAside: new Date(at).toLocaleDateString('en-CA'), told: '', returned: '', note: '' },
    }
    if (have.has(key(row.id, line.from))) continue
    have.add(key(row.id, line.from)); await shelf.put(e)
  }
}
export const isAside = (c: Checked, entries: Entry[]) => !!c.best && entries.some(e => e.steps?.aside && key(e.rowId, e.record?.from) === key(c.best!.row.id, c.line.from))
