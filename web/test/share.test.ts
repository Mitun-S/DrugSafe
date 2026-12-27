import { expect, test, vi } from 'vitest'
vi.mock('../src/store.ts', () => ({ kv: {}, shelf: {} }))
const { finding, toShare } = await import('../src/share.ts')
const e = { id: 7, at: '2026-12-01T00:00:00.000Z', name: 'x', batch: 'SR-13', exp: '2027-04', text: 'private words', photo: 'data:photo', answer: 'MATCH' as const, rowId: 'abcd1234', listMonth: '2026-11', checkedTo: '2026-11', record: { held: '12 strips', sold: '3', from: 'Kovai', setAside: '', told: '', returned: '', note: 'private note' } }

test('only the case itself leaves the phone', () => {
  const s = JSON.stringify(finding(e))
  for (const secret of ['private', 'photo', 'sold']) expect(s).not.toContain(secret)
  expect(finding(e)).toMatchObject({ client_id: '7', batch: 'SR-13', held: 12, supplier: 'Kovai', steps: { aside: null } })
})
test('practice cases are never sent as real ones', () => {
  const all = [e, { ...e, id: 8, practice: true }, { ...e, id: 9, answer: 'NOT_LISTED' as const }, { ...e, id: 10, rowId: '' }]
  expect(toShare(all, false).map(x => x.id)).toEqual([7]); expect(toShare(all, true).map(x => x.id)).toEqual([7, 8])
})
