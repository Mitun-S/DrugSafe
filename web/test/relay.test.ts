import { readFileSync } from 'node:fs'
import { expect, test } from 'vitest'
import { prepareZXingModule, readBarcodes, writeBarcode } from 'zxing-wasm/full'
import { goodGtin, packCode, parts, type Scanned } from '../src/core/gs1.ts'
import { newer, Receiver, sender, unwrap, wrap } from '../src/core/relay.ts'

const at = (f: string) => new URL('../public/' + f, import.meta.url), man = JSON.parse(readFileSync(at('ledger/manifest.json'), 'utf8'))
const info = man.files.at(-1), raw = new Uint8Array(readFileSync(at('ledger/' + info.file))), list = { month: info.month, sig: info.sig, raw }
const packet = await wrap([list])
const why = (p: Promise<unknown>) => p.then(() => 'accepted', e => (e as Error).message)
let seed = 7
const rnd = () => { seed = (Math.imul(seed, 1103515245) + 12345) >>> 0; return seed / 2 ** 32 }
async function through(lost: number, from = 0) { // how many frames were shown before the list was whole
  const s = await sender(packet), r = new Receiver()
  for (let i = from; i < from + 2000; i++) { if (rnd() < lost) continue; const p = await r.add(s.frame(i)); if (p) return { p, shown: i + 1 - from, blocks: s.blocks } }
  throw new Error('never finished')
}

test('the list arrives whole with 0, 30 and 60% of the frames lost', async () => {
  for (const lost of [0, 0.3, 0.6]) for (let k = 0; k < 20; k++) {
    const { p, shown, blocks } = await through(lost)
    expect(Buffer.compare(Buffer.from(p), Buffer.from(packet))).toBe(0)
    expect(shown).toBeLessThan(blocks / (1 - lost) * 1.6 + 12)
  }
  expect((await unwrap(packet))[0].month).toBe(info.month)
})
test('a phone that starts late, or sees frames twice, still gets it', async () => {
  expect((await through(0.3, 5000)).p.length).toBe(packet.length)
  const s = await sender(packet), r = new Receiver()
  let p = null
  for (let i = 0; !p; i++) { p = await r.add(s.frame(i)) ?? await r.add(s.frame(i)); expect(i).toBeLessThan(200) }
})
test('a stray code changes nothing, and another sender can take over', async () => {
  const a = await sender(packet), b = await sender((await wrap([list, list]))), r = new Receiver()
  for (let i = 0; i < 10; i++) await r.add(a.frame(i))
  await r.add(b.frame(0)); await r.add(new Uint8Array(40)); await r.add(new Uint8Array())
  expect(r.got).toBe(10)
  for (let i = 0; i < 6; i++) await r.add(b.frame(i))
  expect(r.blocks).toBe(b.blocks)
})
test('one changed byte is refused, in a frame or in the list', async () => {
  const s = await sender(packet), r = new Receiver()
  const run = async () => { for (let i = 0; i < 200; i++) { const f = s.frame(i); if (i === 4) f[100] ^= 1; if (await r.add(f)) return 'accepted' } }
  expect(await why(run())).toBe('BAD_FRAMES')
  for (const i of [0, 700, raw.length - 1]) { const bad = raw.slice(); bad[i] ^= 1; expect(await why(unwrap(await wrap([{ ...list, raw: bad }])))).toBe('BAD_SIGNATURE') }
})
test('things that are not a list are refused', async () => {
  const fdc = { month: '', raw: new Uint8Array(readFileSync(at('data/fdc.json'))), sig: readFileSync(at('data/fdc.sig'), 'utf8').trim() }
  expect(await why(unwrap(await wrap([fdc])))).toBe('NOT_A_LIST') // signed by us, but it is the ban file
  const gz = async (b: BlobPart) => new Uint8Array(await new Response(new Blob([b]).stream().pipeThrough(new CompressionStream('gzip'))).arrayBuffer())
  for (const junk of [new Uint8Array(), new Uint8Array(500).fill(7), packet.slice(0, 9000), await gz('hello'), await gz('{"files":[]}\n'), await gz('null\n'), await gz(new Uint8Array(25e6))]) expect(await why(unwrap(junk))).toBe('NOT_A_LIST')
})
test('an older list cannot replace a newer one, and a missing month is not hidden', () => {
  const m = (...x: string[]) => x.map(month => ({ month })), say = (f: () => unknown) => { try { return f() } catch (e) { return (e as Error).message } }
  expect(say(() => newer(m('2026-11'), '2026-11'))).toBe('OLD')
  expect(say(() => newer(m('2026-09', '2026-10'), '2026-11'))).toBe('OLD')
  expect(say(() => newer(m('2027-01'), '2026-11'))).toBe('GAP')
  expect(newer(m('2027-01', '2026-11', '2026-12'), '2026-11')).toEqual(m('2026-12', '2027-01'))
})

const wasm = readFileSync(new URL('../node_modules/zxing-wasm/dist/full/zxing_full.wasm', import.meta.url))
await prepareZXingModule({ overrides: { wasmBinary: wasm.buffer.slice(wasm.byteOffset, wasm.byteOffset + wasm.length) as ArrayBuffer }, fireImmediately: true })
/** A code as a camera sees it: turned a little, blurred, grey and noisy. */
function shot(s: { width: number; height: number; data: ArrayLike<number> }, dot: number, turn: number, noise: number) {
  const n = Math.round((Math.max(s.width, s.height) + 16) * dot), data = new Uint8ClampedArray(n * n * 4).fill(255), c = Math.cos(turn), z = Math.sin(turn)
  const ink = (x: number, y: number) => { const dx = x - n / 2, dy = y - n / 2, u = Math.floor((dx * c + dy * z) / dot + s.width / 2), v = Math.floor((dy * c - dx * z) / dot + s.height / 2); return u >= 0 && v >= 0 && u < s.width && v < s.height ? s.data[v * s.width + u] : 255 }
  for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) { let t = 0; for (const [a, b] of [[0, 0], [1, 0], [0, 1], [1, 1]]) t += ink(x + a, y + b); const g = 45 + (t / 4) * 0.6 + (rnd() - 0.5) * noise, i = (y * n + x) * 4; data[i] = data[i + 1] = data[i + 2] = g }
  return { data, width: n, height: n, colorSpace: 'srgb' } as ImageData
}
test('the real QR pictures carry the list, blurred, tilted and with a third missed', async () => {
  const s = await sender(packet), r = new Receiver()
  let got = null, seen = 0, read = 0
  for (let i = 0; !got && i < 200; i++) {
    if (rnd() < 0.3) continue
    const o = await writeBarcode(s.frame(i), { format: 'QRCode', ecLevel: 'L' }), c = await readBarcodes(shot(o.symbol, 4, 0.12, 40), { formats: ['QRCode'], maxNumberOfSymbols: 1 })
    seen++; if (c[0]?.isValid) { read++; got = await r.add(c[0].bytes) }
  }
  expect((await unwrap(got!))[0].file.rows.length).toBe(info.rows)
  expect(read / seen).toBeGreaterThan(0.9)
}, 30000)

const text = (t: string): Scanned => ({ format: 'QRCode', text: t, bytes: new TextEncoder().encode(t), gs1: false })
test('batch and expiry come out of real Data Matrix, QR and Code 128 pictures', async () => {
  for (const format of ['DataMatrix', 'QRCode', 'Code128'] as const) {
    const o = await writeBarcode('(01)08901234567890(17)271100(10)SR-13(21)X9', { format, options: 'gs1' })
    const [c] = await readBarcodes(shot(o.symbol, format === 'Code128' ? 3 : 5, 0.03, 20))
    expect(packCode({ format, text: c.text, bytes: c.bytes, gs1: c.contentType === 'GS1' }), format).toEqual({ kind: 'gs1', batch: 'SR-13', exp: '2027-11', gtin: '08901234567890' })
  }
})
test('GS1 parts follow the rules or nothing is believed', () => {
  expect(parts('10AB12\x1d17271130')).toEqual({ 10: 'AB12', 17: '271130' })
  expect(parts('01089012345678901727113')).toBeNull() // cut short
  expect(parts('99')).toBeNull(); expect(parts('hello')).toBeNull(); expect(parts('10A\x1d10B')).toBeNull()
  expect(goodGtin('08901234567890')).toBe(true); expect(goodGtin('08901234567895')).toBe(false)
  const gs1 = (s: string) => packCode({ ...text(s), gs1: true })
  expect(gs1('0108901234567895' + '10AB12').kind).toBe('text') // wrong check digit
  expect(gs1('010890123456789010AB12\x1d17271399')).toMatchObject({ kind: 'gs1', batch: 'AB12', exp: '' }) // month 13 is not an expiry
  expect(packCode(text('(01)08901234567890(10)T-77(17)280200'))).toMatchObject({ batch: 'T-77', exp: '2028-02' })
  expect(packCode(text('https://id.example.com/01/08901234567890/10/T%2F77?17=280229'))).toMatchObject({ kind: 'gs1', batch: 'T/77', exp: '2028-02' })
})
test('other codes are shown as text and never guessed at', () => {
  expect(packCode(text('Name: Coldrif\nBatch No: SR-13\nMfg: 05/2025\nExp Date: APR 2027'))).toMatchObject({ kind: 'text', batch: 'SR-13', exp: '2027-04' })
  for (const t of ['https://maker.example/verify?id=ABT24001', 'ABT24001', '8901234567890', 'Batch testing done', 'Batch No: PENDING', 'UPI://pay?pa=x']) expect(packCode(text(t)), t).toMatchObject({ kind: 'text', batch: '' })
})
