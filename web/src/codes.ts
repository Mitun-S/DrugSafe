import type { Scanned } from './core/gs1.ts'

let worker: Worker | null = null, next = 1
const waiting = new Map<number, [(v: never) => void, (e: Error) => void]>()
function ask<T>(msg: object): Promise<T> {
  if (!worker) { // started only when a camera or a code is needed
    worker = new Worker(new URL('./codeworker.ts', import.meta.url), { type: 'module' })
    worker.onmessage = ({ data: { id, out, error } }) => { const w = waiting.get(id); waiting.delete(id); error ? w?.[1](new Error(error)) : w?.[0](out as never) }
    worker.onerror = () => { for (const [, no] of waiting.values()) no(new Error('CODE_READER')); waiting.clear(); worker = null }
  }
  return new Promise<T>((ok, no) => { const id = next++; waiting.set(id, [ok as (v: never) => void, no]); worker!.postMessage({ id, ...msg }) })
}
export const readCodes = (img: ImageData, frames = false) => ask<Scanned[]>({ img, frames })
export const drawCode = (draw: Uint8Array) => ask<{ size: number; dots: Uint8ClampedArray }>({ draw })

let still: HTMLCanvasElement | null = null
/** The picture the camera shows now, no longer than `max` on its long side. */
export function look(v: HTMLVideoElement, max: number): ImageData | null {
  if (!v.videoWidth) return null
  const k = Math.min(1, max / Math.max(v.videoWidth, v.videoHeight))
  still ??= document.createElement('canvas'); still.width = Math.round(v.videoWidth * k); still.height = Math.round(v.videoHeight * k)
  const c = still.getContext('2d', { willReadFrequently: true })!
  c.drawImage(v, 0, 0, still.width, still.height)
  return c.getImageData(0, 0, still.width, still.height)
}
