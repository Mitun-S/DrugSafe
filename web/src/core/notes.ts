// Return notes for a supplier. A rule writes the note from the official row, and a second rule checks it against the list again.
// Neither can confirm a match: only lines a person has set aside get a note.
import { norm, type Row } from './score.ts'
import type { StockLine } from './stock.ts'

export type NoteLine = { n: number; medicine: string; batch: string; maker: string; exp: string; qty: number; listed: string; reason: string; lab: string; rowId: string }
export type Note = { supplier: string; list: string; lines: NoteLine[] }

export const writeNote = (supplier: string, items: { line: StockLine; row: Row }[], list: string): Note => ({
  supplier, list,
  lines: items.map(({ line, row }) => ({ n: line.n, medicine: row.brand || row.product, batch: row.batch, maker: row.maker, exp: row.exp, qty: line.qty, listed: row.months.at(-1)!, reason: row.reason, lab: row.lab, rowId: row.id })),
})
/** Every batch, maker, expiry, month and reason must equal the list row, and a person must have set the line aside. Returns the line numbers that fail. */
export function checkNote(note: Note, rows: Row[], confirmed: Set<number>): number[] {
  const byId = new Map(rows.map(r => [r.id, r]))
  return note.lines.filter(l => {
    const r = byId.get(l.rowId)
    return !r || !confirmed.has(l.n) || norm(r.batch) !== norm(l.batch) || r.maker !== l.maker || r.exp !== l.exp || r.reason !== l.reason || r.lab !== l.lab || !r.months.includes(l.listed) || l.listed > note.list || !(l.qty >= 0)
  }).map(l => l.n)
}
