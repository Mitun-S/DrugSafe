// Opens and checks a stock file away from the screen, so typing and scrolling stay smooth.
import { findBan, type Ban } from './core/bans.ts'
import type { Row } from './core/score.ts'
import { checkLine, openStock, StockError, stockLines, type Checked, type Columns, type Sheet, type StockLine } from './core/stock.ts'

export type Found = { lines: StockLine[]; flagged: Checked[]; bans: { n: number; id: string }[]; noDate: number }
type Ask = { raw?: Uint8Array; sheet?: Sheet; cols?: Columns; lines?: StockLine[]; rows: Row[]; bans: Ban[] }
self.onmessage = async ({ data }: MessageEvent<Ask>) => {
  try {
    const sheet = data.raw ? await openStock(data.raw) : data.sheet
    if (data.raw) self.postMessage({ sheet })
    if (sheet && data.cols) sheet.cols = data.cols
    if (sheet && sheet.cols.batch < 0) throw new StockError('NO_BATCH')
    const lines = data.lines ?? stockLines(sheet!), flagged: Checked[] = [], bans: Found['bans'] = [], names = new Map<string, string>()
    if (!lines.length) throw new StockError('EMPTY')
    lines.forEach((line, i) => {
      const c = checkLine(line, data.rows)
      if (c.answer !== 'NOT_LISTED') flagged.push(c)
      let id = names.get(line.name)
      if (id === undefined) names.set(line.name, (id = findBan(line.name, data.bans)?.id ?? ''))
      if (id) bans.push({ n: line.n, id })
      if (i % 250 === 249) self.postMessage({ part: i / lines.length })
    })
    self.postMessage({ done: { lines, flagged, bans, noDate: lines.filter(l => !l.exp).length } satisfies Found })
  } catch (e) { self.postMessage({ error: e instanceof StockError ? e.message : 'BAD_FILE' }) }
}
