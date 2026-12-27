import { readFileSync } from 'node:fs'
import { expect, test } from 'vitest'
import { merge, open, type Manifest } from '../src/core/pack.ts'
import { batchLevel, dateLevel, differing, edits, type Row } from '../src/core/score.ts'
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
