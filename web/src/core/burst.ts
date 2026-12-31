// Many frames of one pack, one answer. Frames of the same pack repeat the same mistakes, so their evidence is
// averaged, never added: five copies of one frame must say exactly what one frame says.
import type { Fields, Spot } from './fields.ts'
import type { Img } from './ocr.ts'
import { margin } from './picture_check.ts'
import { fold, edits, type Pack, type Row } from './score.ts'
import { CLOSE, decide, type Verdict } from './verdict.ts'
import { WEIGHTS } from './weights.ts'

/** One hopeless frame may pull the average down only this far. */
const FLOOR = -8
export const MOST = 5 // frames read before the app settles for what it has

export type Look = (read: string, listed: string) => number
export class Burst {
  readonly frames: Fields[] = []
  private answers: string[] = []

  /** False when this frame shows another pack: its labelled batch is far from what the others say. */
  add(f: Fields): boolean {
    const now = this.pack().batches[0]
    if (now && f.labelled && f.batches.length && f.batches.every(b => far(b, now))) return false
    this.frames.push(f)
    return true
  }
  /** Frames that show a batch. A printed "Batch No." label beats a code-like word without one. */
  private seen() { const l = this.frames.filter(f => f.labelled && f.spots.length); return l.length ? l : this.frames.filter(f => f.spots.length) }

  /** How well a code fits the photos: the average, over the frames, of its chance against that frame's own guess. */
  private fits(code: string, frames = this.seen()) {
    return frames.reduce((a, f) => a + Math.max(FLOOR, ...f.spots.map((s: Spot, i) => (f.batches[i] === code ? 0 : margin(s, code)))), 0) / (frames.length || 1)
  }
  look: Look = (read, listed) => this.fits(listed) - this.fits(read)

  pack(): Pack & { spots: Spot[] } {
    const frames = this.seen()
    const codes = [...new Set(frames.flatMap(f => f.batches))].map(c => ({ c, at: this.fits(c, frames) })).sort((a, b) => b.at - a.at)
    // a guess that only some frames made counts only when the photos together support it nearly as well as the best one
    const batches = codes.filter(x => x.at >= codes[0].at + CLOSE).slice(0, 6).map(x => x.c)
    const words = [...new Set(this.frames.flatMap(f => f.text.split(/\s+/)))].join(' ')
    return { batches, exp: agreed(this.frames.map(f => f.exp)), text: this.frames.length === 1 ? this.frames[0].text : words, spots: frames.flatMap(f => f.spots) }
  }
  verdict(rows: Row[]): Verdict { return decide(this.pack(), rows, WEIGHTS, this.seen().length ? this.look : []) }

  /** Call once after each frame. True when two answers in a row are the same clear answer, or enough frames were read. */
  settled(v: Verdict): boolean {
    this.answers.push(`${v.answer}|${v.best?.row.id ?? ''}`)
    const [a, b] = this.answers.slice(-2)
    return this.frames.length >= MOST || (!!b && a === b && (v.answer === 'MATCH' || (v.answer === 'NOT_LISTED' && !!this.pack().batches.length)))
  }
}
const far = (a: string, b: string) => edits(fold(a), fold(b)) > 2 && !fold(a).includes(fold(b)) && !fold(b).includes(fold(a))

/** The value most frames read. When the runner-up has more than half its votes, nobody knows, and it counts as not read. */
export function agreed(all: string[]): string {
  const n = new Map<string, number>()
  for (const x of all) if (x) n.set(x, (n.get(x) ?? 0) + 1)
  const [a, b] = [...n].sort((p, q) => q[1] - p[1])
  return !a || (b && b[1] * 2 > a[1]) ? '' : a[0]
}

export type Box = { x: number; y: number; w: number; h: number } // shares of the picture, 0 to 1
/** Where the batch and dates are, so the next frames need not be searched whole. Null: look everywhere. */
export function zone(f: Fields, img: { width: number; height: number }): Box | null {
  if (!f.labelled || !f.exp) return null
  const q = f.spots.map(s => s.line.quad), tall = Math.max(...q.map(p => Math.hypot(p[3][0] - p[0][0], p[3][1] - p[0][1])))
  const ys = q.flat().map(p => p[1]), top = Math.max(0, Math.min(...ys) - 3 * tall), end = Math.min(img.height, Math.max(...ys) + 5 * tall)
  return end - top > img.height * 0.8 ? null : { x: 0, y: top / img.height, w: 1, h: (end - top) / img.height }
}
export function crop(img: Img, b: Box): Img {
  const x = Math.round(b.x * img.width), y = Math.round(b.y * img.height), w = Math.round(b.w * img.width), h = Math.min(img.height - y, Math.round(b.h * img.height)), data = new Uint8ClampedArray(w * h * 4)
  for (let j = 0; j < h; j++) { const s = ((y + j) * img.width + x) * 4; data.set(img.data.subarray(s, s + w * 4), j * w * 4) }
  return { data, width: w, height: h }
}
