// Many frames and the next best look, tried with made-up reader tables so every case is exact.
import { readFileSync, readdirSync } from 'node:fs'
import { expect, test } from 'vitest'
import { nextLook } from '../src/core/ask.ts'
import { agreed, Burst, crop, zone } from '../src/core/burst.ts'
import { pickFields, type Fields } from '../src/core/fields.ts'
import { LETTERS } from '../src/core/letters.ts'
import { decode } from '../src/core/ocr.ts'
import { merge } from '../src/core/pack.ts'
import { dateLevel } from '../src/core/score.ts'
import { decide, judge } from '../src/core/verdict.ts'

const dir = new URL('../public/ledger/', import.meta.url)
const rows = merge(readdirSync(dir).filter(f => /^(base|update)-/.test(f)).map(f => JSON.parse(readFileSync(new URL(f, dir), 'utf8')))).rows
const N = LETTERS.length
/** A line whose reader table says `text`; `doubt` gives a second letter some of the chance at one place. */
function line(text: string, y = 0, doubt?: { at: number; c: string; p: number }) {
  const t = new Float32Array(text.length * 2 * N).fill(1e-6)
  ;[...text].forEach((c, i) => {
    const p = doubt?.at === i ? 1 - doubt.p : 0.98
    t[2 * i * N + LETTERS.indexOf(c)] = p; if (doubt?.at === i) t[2 * i * N + LETTERS.indexOf(doubt.c)] = doubt.p
    t[(2 * i + 1) * N] = 0.98
  })
  return decode(t, text.length * 2, [[0, y], [300, y], [300, y + 20], [0, y + 20]])
}
const frame = (batch: string, exp = '', text = '', doubt?: { at: number; c: string; p: number }): Fields =>
  pickFields([line(`B.No. ${batch}`, 0, doubt && { ...doubt, at: doubt.at + 6 }), ...(exp ? [line(`EXP. ${exp}`, 40)] : []), ...(text ? [line(text, 90)] : [])])
const burst = (...f: Fields[]) => { const b = new Burst(); f.forEach(x => b.add(x)); return b }
const long = rows.filter(r => /^[A-Z]{2,3}\d{5,6}$/.test(r.batch) && r.exp)
const show = (ym: string) => `${ym.slice(5)}/${ym.slice(0, 4)}`

test('five copies of one frame give exactly the answer of one frame, and of the one-photo rule', () => {
  for (const r of long.slice(0, 40)) for (const f of [frame(r.batch, show(r.exp), r.maker.slice(0, 30)), frame(r.batch, '', 'TABLETS'), frame(r.batch.slice(0, -1) + '7', show(r.exp), r.maker.slice(0, 30), { at: r.batch.length - 1, c: r.batch.at(-1)!, p: 0.3 })]) {
    const one = burst(f).verdict(rows), five = burst(f, f, f, f, f).verdict(rows), old = decide(f, rows, undefined, f.spots)
    expect([five.answer, five.best?.row.id, five.best?.total.toFixed(6)]).toEqual([one.answer, one.best?.row.id, one.best?.total.toFixed(6)])
    expect([one.answer, one.best?.row.id]).toEqual([old.answer, old.best?.row.id])
  }
})
test('one frame misread as a listed code does not make a match', () => {
  const r = long.find(x => !rows.some(y => y.batch === x.batch.slice(0, -2) + '99'))!, real = r.batch.slice(0, -2) + '99'
  const good = frame(real, show(r.exp), r.maker.slice(0, 30)), bad = frame(r.batch, show(r.exp), r.maker.slice(0, 30))
  expect(burst(bad).verdict(rows).answer).toBe('MATCH')
  expect(burst(good, good, bad, good, good).verdict(rows).answer).not.toBe('MATCH')
})
test('one bad frame does not hide a listed code', () => {
  const r = long[3], good = frame(r.batch, show(r.exp), r.maker.slice(0, 30)), bad = frame(r.batch.slice(0, -1) + (r.batch.endsWith('4') ? '5' : '4'), show(r.exp))
  expect(burst(bad, good, good).verdict(rows).best?.row.id).toBe(r.id)
})
test('when frames disagree about the expiry it counts as not read', () => {
  expect(agreed(['2027-01', '2027-07'])).toBe('')
  expect(agreed(['2027-01', '2027-01', '2027-07'])).toBe('2027-01')
  expect(agreed(['', '2027-01', ''])).toBe('2027-01')
  expect(agreed([])).toBe('')
})
test('another pack is never mixed in', () => {
  const [a, b] = [long[0], long.find(x => x.batch.slice(0, 2) !== long[0].batch.slice(0, 2))!], all = burst(frame(a.batch))
  expect(all.add(frame(b.batch, show(b.exp)))).toBe(false)
  expect(all.frames).toHaveLength(1)
})
test('a second side adds the missing expiry and settles the answer, both ways', () => {
  const r = long.find(x => burst(frame(x.batch)).verdict(rows).best?.row.id === x.id)!, first = burst(frame(r.batch)), v = first.verdict(rows)
  expect([v.answer, nextLook(v)]).toEqual(['NEAR', 'expiry'])
  first.add(pickFields([line(`EXP. ${show(r.exp)}`)]))
  expect(first.verdict(rows).answer).toBe('MATCH')
  const other = burst(frame(r.batch)); other.add(pickFields([line('EXP. 03/2034')]))
  expect(other.verdict(rows).answer).not.toBe('MATCH')
})
test('it never asks when no field could change the answer', () => {
  for (const r of long.slice(0, 200)) {
    const v = burst(frame(r.batch)).verdict(rows), ask = nextLook(v)
    if (ask === 'expiry') { const s = v.best!, w = 5.27, y = judge({ ...s, exp: 'same', total: s.total + w }), n = judge({ ...s, exp: 'different', total: s.total - 12.55 }); expect(y !== 'NEAR' || n !== 'NEAR').toBe(true) }
  }
  expect(nextLook(burst(frame('ZZQ99887766')).verdict(rows))).toBeNull()
  const r = long[0]; expect(nextLook(burst(frame(r.batch, show(r.exp), r.maker.slice(0, 30))).verdict(rows))).toBeNull()
})
test('it stops early on a clear answer and never reads more than five frames', () => {
  const r = long[0], b = new Burst(), f = frame(r.batch, show(r.exp), r.maker.slice(0, 30))
  b.add(f); expect(b.settled(b.verdict(rows))).toBe(false)
  b.add(f); expect(b.settled(b.verdict(rows))).toBe(true)
  const c = new Burst(); let n = 0
  do { c.add(frame(r.batch)); n++ } while (!c.settled(c.verdict(rows)))
  expect(n).toBeLessThanOrEqual(5)
})
test('the search zone holds the batch line, and the cut copies the right pixels', () => {
  const f = frame('AB12345', '03/2027'), z = zone(f, { width: 300, height: 400 })!
  expect(z.y).toBe(0); expect(z.h).toBeLessThan(0.8)
  const img = { data: new Uint8ClampedArray(4 * 4 * 4).map((_, i) => i), width: 4, height: 4 }, c = crop(img, { x: 0, y: 0.5, w: 1, h: 0.5 })
  expect([c.width, c.height, c.data[0]]).toEqual([4, 2, 32])
})
test('when only the letters are in doubt it asks for a closer look, not for a field that changes nothing', () => {
  const v = burst(frame(long[0].batch)).verdict(rows), s = { ...v.best!, batch: 'one' as const, margin: -5, exp: 'missing' as const, total: 40 }
  expect(nextLook({ answer: 'NEAR', best: s, others: [] })).toBe('closer')
})
test('another expiry never gives MATCH, even when code, maker and medicine all agree', () => {
  for (const r of long.slice(0, 120)) if (dateLevel('2035-12', r.exp) === 'different') expect(decide({ batches: [r.batch], exp: '2035-12', text: `${r.product} ${r.brand} ${r.maker}` }, [r]).answer).not.toBe('MATCH')
})
