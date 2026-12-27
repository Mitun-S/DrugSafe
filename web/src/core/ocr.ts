// Find the lines of print on a photo and read them. Same code in the app and in the tests.
import type * as Ort from 'onnxruntime-web'
import { LETTERS } from './letters.ts'

export type Img = { data: Uint8ClampedArray | Uint8Array; width: number; height: number } // RGBA
type Pt = [number, number]
export type Letter = { c: string; from: number; to: number; p: number }
/** One line of print. `table` is the reader's probability for every letter at every step. */
export type Line = { text: string; letters: Letter[]; quad: Pt[]; table: Float32Array; steps: number; conf: number }

const SIZE = 736 // long side given to the line finder
const HIGH = 48 // line height the reader expects

export class Reader {
  private ort: typeof Ort
  private det: Ort.InferenceSession
  private rec: Ort.InferenceSession
  constructor(ort: typeof Ort, det: Ort.InferenceSession, rec: Ort.InferenceSession) { this.ort = ort; this.det = det; this.rec = rec }

  static async load(ort: typeof Ort, det: Uint8Array, rec: Uint8Array) {
    const o = { graphOptimizationLevel: 'all', logSeverityLevel: 3 } as const
    return new Reader(ort, await ort.InferenceSession.create(det, o), await ort.InferenceSession.create(rec, o))
  }

  async find(img: Img): Promise<Pt[][]> {
    const k = Math.min(1.5, SIZE / Math.max(img.width, img.height))
    const w = Math.max(32, Math.round((img.width * k) / 32) * 32), h = Math.max(32, Math.round((img.height * k) / 32) * 32)
    const x = new Float32Array(3 * w * h), mean = [0.485, 0.456, 0.406], std = [0.229, 0.224, 0.225]
    const sx = img.width / w, sy = img.height / h, px = [0, 0, 0]
    for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) {
      sample(img, (i + 0.5) * sx - 0.5, (j + 0.5) * sy - 0.5, px)
      for (let c = 0; c < 3; c++) x[c * w * h + j * w + i] = (px[2 - c] / 255 - mean[c]) / std[c] // the model was trained on BGR
    }
    const out = await this.det.run({ [this.det.inputNames[0]]: new this.ort.Tensor('float32', x, [1, 3, h, w]) })
    return boxes(out[this.det.outputNames[0]].data as Float32Array, w, h).map(q => q.map(([a, b]) => [a * sx, b * sy] as Pt))
  }

  async readLine(img: Img, quad: Pt[]): Promise<Line> {
    const wide = Math.hypot(quad[1][0] - quad[0][0], quad[1][1] - quad[0][1]), tall = Math.hypot(quad[3][0] - quad[0][0], quad[3][1] - quad[0][1])
    const w = Math.max(48, Math.min(1200, Math.round((HIGH * wide) / Math.max(tall, 1))))
    const x = new Float32Array(3 * HIGH * w), px = [0, 0, 0]
    for (let j = 0; j < HIGH; j++) for (let i = 0; i < w; i++) {
      const u = (i + 0.5) / w, v = (j + 0.5) / HIGH
      const at = (n: 0 | 1) => (1 - v) * ((1 - u) * quad[0][n] + u * quad[1][n]) + v * ((1 - u) * quad[3][n] + u * quad[2][n])
      sample(img, at(0) - 0.5, at(1) - 0.5, px)
      for (let c = 0; c < 3; c++) x[c * HIGH * w + j * w + i] = px[2 - c] / 127.5 - 1
    }
    const out = await this.rec.run({ [this.rec.inputNames[0]]: new this.ort.Tensor('float32', x, [1, 3, HIGH, w]) })
    const o = out[this.rec.outputNames[0]]
    return decode(o.data as Float32Array, o.dims[1], quad)
  }

  /** All lines, top to bottom. */
  async read(img: Img): Promise<Line[]> {
    const lines: Line[] = []
    for (const q of (await this.find(img)).slice(0, 40)) {
      let l = await this.readLine(img, q)
      if (l.conf < 0.75) { // perhaps upside down
        const f = await this.readLine(img, [q[2], q[3], q[0], q[1]])
        if (f.conf > l.conf + 0.1) l = f
      }
      if (l.text.trim() && l.conf > 0.35) lines.push(l)
    }
    return lines
  }
}

function sample(img: Img, x: number, y: number, out: number[]) {
  const { data, width: w, height: h } = img
  x = Math.min(Math.max(x, 0), w - 1); y = Math.min(Math.max(y, 0), h - 1)
  const x0 = x | 0, y0 = y | 0, x1 = Math.min(x0 + 1, w - 1), y1 = Math.min(y0 + 1, h - 1), fx = x - x0, fy = y - y0
  const a = (y0 * w + x0) * 4, b = (y0 * w + x1) * 4, c = (y1 * w + x0) * 4, d = (y1 * w + x1) * 4
  for (let k = 0; k < 3; k++) out[k] = (data[a + k] * (1 - fx) + data[b + k] * fx) * (1 - fy) + (data[c + k] * (1 - fx) + data[d + k] * fx) * fy
}

/** Best letter at each step; repeats and blanks fall away. Keeps which steps each letter came from. */
export function decode(table: Float32Array, steps: number, quad: Pt[]): Line {
  const n = LETTERS.length, letters: Letter[] = []
  let last = 0
  for (let t = 0; t < steps; t++) {
    let k = 0
    for (let c = 1; c < n; c++) if (table[t * n + c] > table[t * n + k]) k = c
    const p = table[t * n + k]
    if (k && k === last) { const l = letters[letters.length - 1]; l.to = t; if (p > l.p) l.p = p }
    else if (k) letters.push({ c: LETTERS[k], from: t, to: t, p })
    last = k
  }
  const conf = letters.length ? letters.reduce((a, l) => a + l.p, 0) / letters.length : 0
  return { text: letters.map(l => l.c).join(''), letters, quad, table: table.slice(), steps, conf }
}

/** Blobs in the "is this print?" map, each with its smallest slanted box, grown a little. */
function boxes(map: Float32Array, w: number, h: number): Pt[][] {
  const seen = new Uint8Array(w * h), stack: number[] = [], out: Pt[][] = []
  for (let s = 0; s < w * h; s++) {
    if (seen[s] || map[s] < 0.3) continue
    let sum = 0, n = 0
    const lo = new Map<number, [number, number]>()
    stack.push(s); seen[s] = 1
    while (stack.length) {
      const p = stack.pop()!, x = p % w, y = (p / w) | 0
      sum += map[p]; n++
      const r = lo.get(y)
      if (!r) lo.set(y, [x, x]); else { if (x < r[0]) r[0] = x; if (x > r[1]) r[1] = x }
      for (const q of [x ? p - 1 : -1, x < w - 1 ? p + 1 : -1, y ? p - w : -1, y < h - 1 ? p + w : -1])
        if (q >= 0 && !seen[q] && map[q] >= 0.3) { seen[q] = 1; stack.push(q) }
    }
    if (n < 12 || sum / n < 0.5) continue
    const edge: Pt[] = []
    for (const [y, [a, b]] of lo) edge.push([a, y], [b + 1, y], [a, y + 1], [b + 1, y + 1])
    const q = smallestBox(edge)
    if (q) out.push(q)
  }
  return out.sort((a, b) => a[0][1] - b[0][1])
}

function hull(p: Pt[]): Pt[] {
  p.sort((a, b) => a[0] - b[0] || a[1] - b[1])
  const half = (pts: Pt[]) => {
    const o: Pt[] = []
    for (const c of pts) {
      while (o.length > 1 && (o[o.length - 1][0] - o[o.length - 2][0]) * (c[1] - o[o.length - 2][1]) - (o[o.length - 1][1] - o[o.length - 2][1]) * (c[0] - o[o.length - 2][0]) <= 0) o.pop()
      o.push(c)
    }
    o.pop()
    return o
  }
  return [...half(p), ...half([...p].reverse())]
}

function smallestBox(points: Pt[]): Pt[] | null {
  const hl = hull(points)
  let best = Infinity, box: number[] = []
  for (let i = 0; i < hl.length; i++) {
    const [ax, ay] = hl[i], [bx, by] = hl[(i + 1) % hl.length], len = Math.hypot(bx - ax, by - ay)
    if (!len) continue
    const c = (bx - ax) / len, s = (by - ay) / len
    let u0 = Infinity, u1 = -Infinity, v0 = Infinity, v1 = -Infinity
    for (const [x, y] of hl) { const u = x * c + y * s, v = -x * s + y * c; u0 = Math.min(u0, u); u1 = Math.max(u1, u); v0 = Math.min(v0, v); v1 = Math.max(v1, v) }
    if ((u1 - u0) * (v1 - v0) < best) { best = (u1 - u0) * (v1 - v0); box = [c, s, u0, u1, v0, v1] }
  }
  let [c, s, u0, u1, v0, v1] = box
  if (!box.length || Math.min(u1 - u0, v1 - v0) < 3) return null
  const grow = (1.5 * (u1 - u0) * (v1 - v0)) / (2 * (u1 - u0 + v1 - v0)) // the finder draws boxes tighter than the print
  u0 -= grow; u1 += grow; v0 -= grow; v1 += grow
  const at = (u: number, v: number): Pt => [u * c - v * s, u * s + v * c]
  let q = [at(u0, v0), at(u1, v0), at(u1, v1), at(u0, v1)]
  // start at the corner that makes the first side the long one, running left to right
  const long = (a: Pt[]) => Math.hypot(a[1][0] - a[0][0], a[1][1] - a[0][1]) >= Math.hypot(a[2][0] - a[1][0], a[2][1] - a[1][1])
  if (!long(q)) q = [q[1], q[2], q[3], q[0]]
  const [dx, dy] = [q[1][0] - q[0][0], q[1][1] - q[0][1]]
  if (dx < 0 && Math.abs(dx) >= Math.abs(dy) || (Math.abs(dy) > Math.abs(dx) && dy < 0)) q = [q[2], q[3], q[0], q[1]]
  return q
}

/** Quarter turns, for packs held sideways or upside down. */
export function turn(img: Img, quarters: 1 | 2 | 3): Img {
  const { data, width: w, height: h } = img, W = quarters === 2 ? w : h, H = quarters === 2 ? h : w
  const src = new Uint32Array(data.buffer, data.byteOffset, w * h), dst = new Uint32Array(W * H)
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const [X, Y] = quarters === 1 ? [h - 1 - y, x] : quarters === 2 ? [w - 1 - x, h - 1 - y] : [y, w - 1 - x]
    dst[Y * W + X] = src[y * w + x]
  }
  return { data: new Uint8ClampedArray(dst.buffer), width: W, height: H }
}

/** Is the photo worth reading? Edge strength for blur, share of blown-out pixels for glare. */
export function quality(img: Img): { blur: boolean; glare: boolean; dark: boolean } {
  const { data, width: w, height: h } = img, step = Math.max(1, Math.round(w / 480))
  const g = (x: number, y: number) => { const i = (y * w + x) * 4; return (data[i] * 3 + data[i + 1] * 6 + data[i + 2]) / 10 }
  let n = 0, s = 0, s2 = 0, hot = 0, light = 0
  for (let y = step; y < h - step; y += step) for (let x = step; x < w - step; x += step) {
    const c = g(x, y), l = 4 * c - g(x - step, y) - g(x + step, y) - g(x, y - step) - g(x, y + step)
    n++; s += l; s2 += l * l; light += c
    if (c > 250) hot++
  }
  return { blur: s2 / n - (s / n) ** 2 < 25, glare: hot / n > 0.3, dark: light / n < 35 }
}
