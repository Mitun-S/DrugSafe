// Passing a signed list from phone to phone as moving QR codes. The camera misses frames, so after the plain
// blocks come repair frames: each is a mix (XOR) of many blocks, and any that arrive fill any that were lost.
// Nothing here is trusted. The receiving phone checks the government list's signature itself.
import { open, type ListFile } from './pack.ts'

export type Signed = { month: string; sig: string; raw: Uint8Array }
export class RelayError extends Error {}
const HEAD = 17, MAGIC = [0x44, 0x53, 1], MAX = 3_000_000, MAX_OPEN = 20_000_000, MAX_BLOCKS = 4000
export const BLOCK = 480

const pipe = (raw: Uint8Array, by: CompressionStream | DecompressionStream) => new Blob([raw as BlobPart]).stream().pipeThrough(by as ReadableWritablePair<Uint8Array, BufferSource>)
function join(parts: Uint8Array[]) { const out = new Uint8Array(parts.reduce((n, p) => n + p.length, 0)); let at = 0; for (const p of parts) { out.set(p, at); at += p.length } return out }
const digest = async (raw: Uint8Array) => new Uint8Array(await crypto.subtle.digest('SHA-256', raw as BufferSource)).slice(0, 6)

/** The lists in one packet: a line that says what is inside, then the exact signed bytes. */
export async function wrap(files: Signed[]): Promise<Uint8Array> {
  const head = new TextEncoder().encode(JSON.stringify({ v: 1, files: files.map(f => ({ size: f.raw.length, sig: f.sig })) }) + '\n')
  return new Uint8Array(await new Response(pipe(join([head, ...files.map(f => f.raw)]), new CompressionStream('gzip'))).arrayBuffer())
}
/** Opens a packet and checks every list in it. Throws NOT_A_LIST or BAD_SIGNATURE. */
export async function unwrap(packet: Uint8Array): Promise<(Signed & { file: ListFile })[]> {
  if (packet.length > MAX) throw new RelayError('NOT_A_LIST')
  const all = await unzip(packet), end = all.indexOf(10)
  let sizes: { size: number; sig: string }[]
  try { sizes = JSON.parse(new TextDecoder().decode(all.subarray(0, end))).files } catch { throw new RelayError('NOT_A_LIST') }
  if (!Array.isArray(sizes) || !sizes.length || sizes.length > 24 || sizes.some(f => !Number.isInteger(f?.size) || f.size < 1 || !/^[0-9a-f]{128}$/.test(f.sig))) throw new RelayError('NOT_A_LIST')
  const out: (Signed & { file: ListFile })[] = []
  let at = end + 1
  for (const { size, sig } of sizes) {
    const raw = all.slice(at, (at += size)), file = await open(raw, sig)
    if (!isList(file)) throw new RelayError('NOT_A_LIST') // our other signed files are not lists
    out.push({ raw, sig, file, month: file.month }) // the month comes from the signed bytes, never from the sender
  }
  if (at !== all.length) throw new RelayError('NOT_A_LIST')
  return out
}
async function unzip(packet: Uint8Array): Promise<Uint8Array> {
  const parts: Uint8Array[] = []
  let size = 0
  try {
    const r = pipe(packet, new DecompressionStream('gzip')).getReader()
    for (;;) {
      const { done, value } = await r.read()
      if (done) break
      if ((size += value.length) > MAX_OPEN) { void r.cancel(); throw 0 } // a small packet that opens into a huge one
      parts.push(value)
    }
  } catch { throw new RelayError('NOT_A_LIST') }
  return join(parts)
}
export const isList = (f: ListFile) => f?.v === 1 && /^20\d\d-(0[1-9]|1[0-2])$/.test(f.month) && Array.isArray(f.rows) && Array.isArray(f.cols) && ['id', 'batch', 'exp', 'months'].every(c => f.cols.includes(c)) && f.rows.every(r => Array.isArray(r) && r.length === f.cols.length) && !!f.missing

const next = (m: string) => { const [y, n] = m.split('-').map(Number); return n === 12 ? `${y + 1}-01` : `${y}-${String(n + 1).padStart(2, '0')}` }
/** Only newer lists, with no month left out: a gap would make a failed batch look unlisted. Throws OLD or GAP. */
export function newer<T extends { month: string }>(got: T[], have: string): T[] {
  const use = [...got].sort((a, b) => a.month.localeCompare(b.month)).filter(f => f.month > have)
  if (!use.length) throw new RelayError('OLD')
  use.reduce((m, f) => { if (f.month !== next(m)) throw new RelayError('GAP'); return f.month }, have)
  return use
}

/** Which blocks are mixed in a repair frame. Both phones work it out from the frame's number. */
function mix(index: number, blocks: number): Uint32Array {
  const m = new Uint32Array(Math.ceil(blocks / 32))
  let s = Math.imul(index, 0x9e3779b1) ^ blocks
  for (let i = 0; i < m.length; i++) { s = (s + 0x6d2b79f5) | 0; let t = Math.imul(s ^ (s >>> 15), 1 | s); t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t; m[i] = t ^ (t >>> 14) }
  if (blocks % 32) m[m.length - 1] &= (1 << blocks % 32) - 1
  if (m.every(x => !x)) m[0] = 1
  return m
}
const xor = (a: Uint8Array | Uint32Array, b: Uint8Array | Uint32Array) => { for (let i = 0; i < a.length; i++) a[i] ^= b[i] }
const has = (m: Uint32Array, i: number) => (m[i >> 5] >>> (i & 31)) & 1

export async function sender(packet: Uint8Array, block = BLOCK) {
  const blocks = Math.ceil(packet.length / block), id = await digest(packet), padded = new Uint8Array(blocks * block)
  padded.set(packet)
  return {
    blocks,
    /** Frame 0, 1, 2 and so on, without end. */
    frame(index: number): Uint8Array {
      const f = new Uint8Array(HEAD + block), v = new DataView(f.buffer)
      f.set(MAGIC); f.set(id, 3); v.setUint32(9, packet.length); v.setUint32(13, index)
      const body = f.subarray(HEAD)
      if (index < blocks) body.set(padded.subarray(index * block, (index + 1) * block))
      else { const m = mix(index, blocks); for (let i = 0; i < blocks; i++) if (has(m, i)) xor(body, padded.subarray(i * block, (i + 1) * block)) }
      return f
    },
  }
}
export const isFrame = (f: Uint8Array) => f.length > HEAD && MAGIC.every((b, i) => f[i] === b)

/** Collects frames in any order. `add` gives the packet once enough have come. */
export class Receiver {
  private id = ''; private size = 0; private block = 0; private other = 0
  private rows = new Map<number, { m: Uint32Array; d: Uint8Array }>()
  blocks = 0
  get got() { return this.rows.size }
  get share() { return this.blocks ? this.rows.size / this.blocks : 0 }

  async add(f: Uint8Array): Promise<Uint8Array | null> {
    if (!isFrame(f)) return null
    const v = new DataView(f.buffer, f.byteOffset, f.length), size = v.getUint32(9), index = v.getUint32(13), block = f.length - HEAD, blocks = Math.ceil(size / block)
    if (!size || size > MAX || blocks > MAX_BLOCKS) return null
    const id = [...f.subarray(3, 9), size, block].join()
    if (id !== this.id) {
      if (this.id && ++this.other < 3) return null // one stray code does not throw the work away
      this.id = id; this.size = size; this.block = block; this.blocks = blocks; this.rows.clear()
    }
    this.other = 0
    const m = index < blocks ? new Uint32Array(Math.ceil(blocks / 32)) : mix(index, blocks), d = f.slice(HEAD)
    if (index < blocks) m[index >> 5] = 1 << (index & 31)
    for (let i = 0; i < blocks; i++) if (has(m, i)) {
      const row = this.rows.get(i)
      if (!row) { this.rows.set(i, { m, d }); break }
      xor(m, row.m); xor(d, row.d)
    }
    return this.rows.size === blocks ? this.finish() : null
  }
  private async finish(): Promise<Uint8Array> {
    const out = new Uint8Array(this.blocks * this.block)
    for (let i = this.blocks - 1; i >= 0; i--) { // every row starts at its own block, so work back from the last
      const { m, d } = this.rows.get(i)!
      for (let j = i + 1; j < this.blocks; j++) if (has(m, j)) xor(d, out.subarray(j * this.block, (j + 1) * this.block))
      out.set(d, i * this.block)
    }
    const packet = out.slice(0, this.size), good = this.id.startsWith([...(await digest(packet))].join() + ',')
    this.id = ''; this.rows.clear(); this.blocks = 0
    if (!good) throw new RelayError('BAD_FRAMES')
    return packet
  }
}
