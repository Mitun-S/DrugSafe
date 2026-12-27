// Check a made-up shop file line by line and score it against its answers.
//   node eval/shop.ts tune     for setting limits
//   node eval/shop.ts test     the score, writes eval/shop_results.json
import { readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { merge } from '../web/src/core/pack.ts'
import { checkLine, openStock, stockLines } from '../web/src/core/stock.ts'

const name = process.argv[2] === 'test' ? 'test' : 'tune'
const at = (f: string) => new URL(f, import.meta.url), dir = at('../web/public/ledger/')
const rows = merge(readdirSync(dir).filter(f => /^(base|update)-/.test(f)).map(f => JSON.parse(readFileSync(new URL(f, dir), 'utf8')))).rows
const truth: [string, string][] = JSON.parse(readFileSync(at(`shop_${name}_answers.json`), 'utf8'))
const t = performance.now()
const sheet = await openStock(new Uint8Array(readFileSync(at(`../demo/shop_${name}.csv`))))
const done = stockLines(sheet).map(l => checkLine(l, rows)), seconds = (performance.now() - t) / 1000
if (done.length !== truth.length) throw new Error(`${done.length} lines read, ${truth.length} expected`)
const n = (kind: string, a: string) => done.filter((d, i) => truth[i][0] === kind && d.answer === a).length
const right = done.filter((d, i) => d.answer === 'MATCH' && d.best!.row.id === truth[i][1]).length, flagged = done.filter(d => d.answer === 'MATCH').length
const out = {
  note: 'Made-up shop, real listed codes with typing changes.', lines: done.length, seconds: +seconds.toFixed(2), columns: sheet.cols,
  listed: { match: n('listed', 'MATCH'), near: n('listed', 'NEAR'), missed: n('listed', 'NOT_LISTED') + n('listed', 'UNREAD') },
  one_character_away: { match: n('sister', 'MATCH'), near: n('sister', 'NEAR'), not_listed: n('sister', 'NOT_LISTED') },
  other: { match: n('other', 'MATCH'), near: n('other', 'NEAR'), not_listed: n('other', 'NOT_LISTED') },
  precision: +(100 * right / flagged).toFixed(1), review_share: +(100 * done.filter(d => d.answer === 'NEAR').length / done.length).toFixed(1),
}
console.log(JSON.stringify(out, null, 1))
if (name === 'tune') done.forEach((d, i) => { if ((truth[i][0] === 'listed' && d.answer !== 'MATCH') || (truth[i][0] !== 'listed' && d.answer !== 'NOT_LISTED' && truth[i][0] !== 'sister') || (truth[i][0] === 'sister' && d.answer === 'MATCH')) console.log(truth[i][0], d.answer, d.line.batch, d.line.exp, d.line.name, '|', d.line.maker, '=>', d.best?.row.batch, d.best?.row.exp, d.best?.row.product, d.best?.total.toFixed(1)) })
else writeFileSync(at('shop_results.json'), JSON.stringify(out, null, 1) + '\n')
