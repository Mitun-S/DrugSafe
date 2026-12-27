import { readFileSync } from 'node:fs'
import { expect, test } from 'vitest'
import { findBan, type Ban, type BanFile } from '../src/core/bans.ts'
import { checkNote, writeNote } from '../src/core/notes.ts'
import { merge, open, type ListFile } from '../src/core/pack.ts'
import { checkLine, MAX_BYTES, month, openStock, parseCsv, stockLines } from '../src/core/stock.ts'
import { csv } from '../src/screens/Shelf.tsx'

const at = (f: string) => new URL(f, import.meta.url), dir = '../public/ledger/'
const man = JSON.parse(readFileSync(at(dir + 'manifest.json'), 'utf8')) as { files: { file: string }[] }
const rows = merge(man.files.map(f => JSON.parse(readFileSync(at(dir + f.file), 'utf8')) as ListFile)).rows
const raw = (s: string) => new TextEncoder().encode(s)
const bansRaw = new Uint8Array(readFileSync(at('../public/data/fdc.json'))), sig = readFileSync(at('../public/data/fdc.sig'), 'utf8').trim()
const bans: Ban[] = (await open<BanFile>(bansRaw, sig)).rows
const why = (r: Uint8Array) => openStock(r).then(() => 'opened', e => e.message)

test('expiry in every form that billing software prints', () => {
  const same = ['09/28', '09/2028', 'Sep-28', 'SEP 2028', 'September 2028', '30/09/2028', '30-Sep-28', '2028-09-30', '2028-09-30 00:00:00', '09-28', '47026']
  expect(same.map(month)).toEqual(same.map(() => '2028-09'))
  expect(['', 'N/A', '13/28', '0/28', '99', 'ABC-28', '1/1/1990', '28'].map(month)).toEqual(Array(8).fill(''))
})
test('quotes, semicolons, tabs and odd line endings', () => {
  expect(parseCsv('\uFEFFa;b\r\n"x;1";"say ""hi"""\r\n\r\ny;2')).toEqual([['a', 'b'], ['x;1', 'say "hi"'], ['y', '2']])
  expect(parseCsv('a\tb\rc\td')).toEqual([['a', 'b'], ['c', 'd']])
  expect(parseCsv('a,b\n"never closed,1\n2')).toHaveLength(2)
})
test('an Excel file with a title line, real dates and a formula', async () => {
  const s = await openStock(new Uint8Array(readFileSync(at('stock.xlsx')))), lines = stockLines(s)
  expect(s.cols).toMatchObject({ name: 1, batch: 2, exp: 3, maker: 5, qty: 6, price: 7 })
  expect(lines.map(l => [l.batch, l.exp, l.qty])).toEqual([['SR-13', '2027-04', 4], ['ZZ-99127', '2028-01', 10], ['', '', 1]])
  expect(lines[1]).toMatchObject({ maker: 'X & Y <LABS>', price: 1200.5 })
  expect(lines.map(l => checkLine(l, rows).answer)).toEqual(['MATCH', 'NOT_LISTED', 'UNREAD'])
})
test('a file without a header is still understood', async () => {
  const s = await openStock(raw(Array.from({ length: 12 }, (_, i) => `COLDRIF SYRUP 60ML,SR-${13 + i},04/27,${i}`).join('\n')))
  expect(s.cols).toMatchObject({ name: 0, batch: 1, exp: 2 })
  expect(s.rows).toHaveLength(12)
})
test('bad files give a clear reason and never crash', async () => {
  expect(await why(raw(''))).toBe('EMPTY')
  expect(await why(raw('Item,Batch,Expiry\n'))).toBe('EMPTY')
  expect(await why(raw('%PDF-1.4'))).toBe('PDF')
  expect(await why(new Uint8Array([0xd0, 0xcf, 0x11, 0xe0]))).toBe('OLD_EXCEL')
  expect(await why(new Uint8Array(MAX_BYTES + 1))).toBe('TOO_BIG')
  expect(await why(new Uint8Array(500))).toBe('BAD_FILE')
  expect(await why(raw('Item,Batch\n' + 'A,1\n'.repeat(50_100)))).toBe('TOO_LONG')
  const good = new Uint8Array(readFileSync(at('stock.xlsx')))
  for (const cut of [10, 100, 1000, good.length - 30]) expect(await why(good.slice(0, cut)), `cut at ${cut}`).toBe('BAD_FILE')
  let n = 3
  for (let i = 0; i < 60; i++) { // any broken byte: opened or a known reason, nothing else
    const b = good.slice(); for (let k = 0; k < 4; k++) b[(n = (n * 48271) % 2147483647) % b.length] ^= 1 + (n % 255)
    expect(['opened', 'BAD_FILE', 'EMPTY', 'TOO_BIG', 'TOO_LONG']).toContain(await why(b))
  }
})
test('the made-up shop: every planted batch found, no false match', async () => {
  const truth: [string, string][] = JSON.parse(readFileSync(at('../../eval/shop_test_answers.json'), 'utf8'))
  const done = stockLines(await openStock(new Uint8Array(readFileSync(at('../public/demo/shop.csv'))))).map(l => checkLine(l, rows))
  expect(done.filter((d, i) => d.answer === 'MATCH' && d.best!.row.id !== truth[i][1])).toEqual([])
  expect(done.filter((d, i) => truth[i][0] === 'listed' && d.answer !== 'MATCH')).toEqual([])
})
test('a ban counts only for the same medicines, form and strength', async () => {
  const id = (s: string) => findBan(s, bans)?.notice ?? ''
  expect(bans).toHaveLength(189)
  expect(id('AMOXYCILLIN + SERRATIOPEPTIDASE TAB')).toBe('S.O. 3072(E)')
  expect(id('Cetirizine HCl, Phenylephrine HCl & PCM Tablets')).toBe('S.O. 3385(E)')
  expect(id('MEFENAMIC ACID + PCM INJ')).toBe('S.O. 3293(E)')
  for (const s of ['MEFENAMIC ACID+PARACETAMOL TAB', 'ACECLOFENAC 100MG+PARACETAMOL 325MG TAB', 'ACECLOFENAC+PARACETAMOL', 'NIMESULIDE+PARACETAMOL TAB', 'Ampicillin & Bromhexine Capsules', 'PARACETAMOL 500', '', '+ + +']) expect(id(s), s).toBe('')
  const bad = bansRaw.slice(); bad[900] ^= 1
  await expect(open(bad, sig)).rejects.toThrow('BAD_SIGNATURE')
})
test('a return note is refused unless it equals the list and a person set the line aside', () => {
  const row = rows.find(r => r.batch === 'SR-13')!, line = { n: 7, name: 'COLDRIF', batch: 'SR13', exp: '2027-04', maker: 'SRESAN', qty: 4, price: 90, from: 'X' }
  const note = writeNote('X', [{ line, row }], '2026-11'), change = (c: object) => ({ ...note, lines: [{ ...note.lines[0], ...c }] })
  expect(checkNote(note, rows, new Set([7]))).toEqual([])
  expect(checkNote(note, rows, new Set())).toEqual([7])
  for (const c of [{ batch: 'SR-14' }, { maker: 'Another maker' }, { exp: '2028-04' }, { listed: '2020-01' }, { reason: 'x' }, { rowId: 'x' }]) expect(checkNote(change(c), rows, new Set([7])), JSON.stringify(c)).toEqual([7])
})
test('exported cells cannot run as formulas', () => {
  const e = { id: 1, at: '', name: '=1+1', batch: '+A', exp: '', text: '', photo: '', answer: 'MATCH' as const, rowId: '', listMonth: '', checkedTo: '' }
  expect(csv([e])).toContain('"\'=1+1","\'+A"')
})
