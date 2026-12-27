import { readFileSync } from 'node:fs'
import { expect, test } from 'vitest'
import { merge, open, type Manifest } from '../src/core/pack.ts'
import { batchLevel, dateLevel, differing, edits, type Row } from '../src/core/score.ts'
import { T } from '../src/i18n.ts'
import { LETTERS } from '../src/core/letters.ts'
import { decode } from '../src/core/ocr.ts'
import { pickFields } from '../src/core/fields.ts'
import { margin } from '../src/core/picture_check.ts'
import { decide } from '../src/core/verdict.ts'

const dir = new URL('../public/ledger/', import.meta.url)
const man: Manifest = JSON.parse(readFileSync(new URL('manifest.json', dir), 'utf8'))
const raw = man.files.map(f => new Uint8Array(readFileSync(new URL(f.file, dir))))
const files = await Promise.all(man.files.map((f, i) => open(raw[i], f.sig)))
const ledger = merge(files)
const coldrif = ledger.rows.find(r => r.batch === 'SR-13')!
const ask = (batch: string, exp = '', text = '') => decide({ batches: [batch], exp, text }, ledger.rows)

test('a changed byte is refused', async () => {
  const bad = raw[0].slice(); bad[500] ^= 1
  await expect(open(bad, man.files[0].sig)).rejects.toThrow('BAD_SIGNATURE')
})
test('the update adds rows and keeps old months', () => {
  expect(ledger.month).toBe('2026-11')
  expect(ledger.rows.length).toBeGreaterThan(merge([files[0]]).rows.length)
  expect(ledger.missing).toContain('Tamil Nadu')
})
test('Coldrif SR-13 matches with expiry and maker', () => {
  const v = ask('SR-13', '2027-04', 'Coldrif Syrup Sresan Pharmaceutical')
  expect([v.answer, v.best?.row.id]).toEqual(['MATCH', coldrif.id])
})
test('letters read as digits still match', () => {
  expect(ask('5R-I3', '2027-04', 'Sresan').answer).toBe('MATCH')
})
test('a batch code alone never gives MATCH, for every listed row', () => {
  const seen = ledger.rows.filter((_, i) => i % 15 === 0).filter(r => ask(r.batch).answer === 'MATCH')
  expect(seen).toEqual([])
})
test('a listed code typed alone always asks, and with its expiry and name always matches', () => {
  const silent = ledger.rows.filter((_, i) => i % 9 === 0).filter(r => ask(r.batch).answer !== 'NEAR')
  expect(silent.map(r => r.batch)).toEqual([])
  const missed = ledger.rows.filter((r, i) => i % 9 === 0 && r.exp).filter(r => ask(r.batch, r.exp, r.product + ' ' + r.maker).answer !== 'MATCH')
  expect(missed.map(r => r.batch)).toEqual([])
})
test('a different expiry never gives MATCH', () => {
  expect(ask('SR-13', '2029-11', 'Coldrif Sresan').answer).not.toBe('MATCH')
})
test('one digit away is never MATCH', () => {
  const near = ledger.rows.find(r => /^[A-Z]{3}\d{6}$/.test(r.batch) && r.exp)! as Row
  for (const d of '0123456789') {
    const code = near.batch.slice(0, -1) + d
    if (ledger.rows.some(r => r.batch === code)) continue
    expect(ask(code, near.exp, near.maker + ' ' + near.product).answer).toBe('NEAR')
  }
})
test('unread batch says so', () => expect(ask('').answer).toBe('UNREAD'))
test('levels', () => {
  expect(batchLevel('0431', '431')).toBe('exact')
  expect(batchLevel('B24O1', '82401')).toBe('lookalike')
  expect(batchLevel('T24H459A', 'T24H458A')).toBe('one')
  expect(dateLevel('2027-04', '2027-05')).toBe('digit')
  expect(differing('SR-18', 'SR-13')).toEqual([4])
  expect(differing('5BT-3488', 'SBT-3483')).toEqual([7])
  expect(differing('5R-13', 'SR-13')).toEqual([0])
})
test('the fast edit distance equals the plain one', () => {
  const plain = (a: string, b: string): number => {
    const d = Array.from({ length: a.length + 1 }, (_, i) => Array.from({ length: b.length + 1 }, (_, j) => (i ? (j ? 0 : i) : j)))
    for (let i = 1; i <= a.length; i++) for (let j = 1; j <= b.length; j++)
      d[i][j] = Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1))
    return Math.min(3, d[a.length][b.length])
  }
  let n = 7
  const r = (k: number) => (n = (n * 48271) % 2147483647) % k
  const wrong = []
  for (let i = 0; i < 20000; i++) {
    const make = () => Array.from({ length: r(9) }, () => 'AEK3479T'[r(8)]).join('')
    const a = make(), b = i % 2 ? make() : a.slice(0, r(9)) + 'K' + a.slice(r(9))
    if (edits(a, b) !== plain(a, b)) wrong.push([a, b])
  }
  expect(wrong).toEqual([])
})
test('no wording calls a pack safe, and both languages have every line', () => {
  for (const [lang, words] of Object.entries(T)) {
    const text = JSON.stringify(words)
    expect(text, lang).not.toMatch(/\bsafe\b|\bgenuine\b|\bok\b|பாதுகாப்பான/i)
  }
  expect(Object.keys(T.ta.reasons)).toEqual(Object.keys(T.en.reasons))
  expect(T.en.saysNOT_LISTED).toContain('does not mean')
})
/** A made-up reader table: each letter at one step with chance p, a rival letter with the rest. */
function line(text: string, y = 0, doubt: Record<number, [string, number]> = {}, x = 0) {
  const n = LETTERS.length, t = new Float32Array(n * (text.length * 2 + 1)).fill(1e-6)
  for (let i = 0; i <= text.length * 2; i++) t[i * n] = 0.99
  ;[...text].forEach((c, i) => {
    const s = (i * 2 + 1) * n, [r, p] = doubt[i] ?? ['', 0]
    t[s] = 0.001; t[s + LETTERS.indexOf(c)] = 0.98 - p
    if (r) t[s + LETTERS.indexOf(r)] = p
  })
  return decode(t, text.length * 2 + 1, [[x, y], [x + 300, y], [x + 300, y + 20], [x, y + 20]])
}
test('fields from printed lines', () => {
  const f = pickFields([line('B.No. : PAK -515'), line('MFG. 11/2024', 30), line('EXP. OCT.2027', 60), line('M.R.P. Rs.211.47', 90)])
  expect([f.batches, f.exp, f.mfg]).toEqual([['PAK-515'], '2027-10', '2024-11'])
  const g = pickFields([line('Batch No.'), line('ABT 24001', 0, {}, 320), line('Exp. Date', 40), line('04/28', 40, {}, 320)])
  expect([g.batches, g.exp]).toEqual([['ABT 24001'], '2028-04'])
})
test('the picture settles a doubtful character, and only when it is really doubtful', () => {
  const pack = (p: number) => pickFields([line('B.No. SR-18', 0, { 10: ['3', p] }), line('EXP. 04/2027', 30), line('Coldrif Syrup', 60), line('Sresan Pharmaceutical', 90)])
  const close = pack(0.4), sure = pack(0.001)
  expect(margin(close.spots[0], 'SR-13')).toBeGreaterThan(-0.7)
  expect(decide(close, ledger.rows, undefined, close.spots).answer).toBe('MATCH')
  expect(decide(sure, ledger.rows, undefined, sure.spots).answer).toBe('NOT_LISTED') // four characters: too short to call near
})
import { search } from '../src/core/search.ts'
test('search finds a listed batch by its code, by part of it, and by name', () => {
  expect(search(ledger.rows, 'sr-13')[0].id).toBe(coldrif.id)
  expect(search(ledger.rows, 'coldrif').map(r => r.id)).toContain(coldrif.id)
  const silent = ledger.rows.filter((_, i) => i % 40 === 0).filter(r => r.batch.replace(/[^A-Za-z0-9]/g, '').replace(/^0+(?=.)/, '').length > 1 && !search(ledger.rows, r.batch).slice(0, 8).some(x => x.batch === r.batch))
  expect(silent.map(r => r.batch)).toEqual([])
  expect(search(ledger.rows, '<script>')).toEqual([])
  expect(search(ledger.rows, 'a')).toEqual([])
})
