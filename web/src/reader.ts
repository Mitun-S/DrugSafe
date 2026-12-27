import type { Fields } from './core/fields.ts'
import type { Img } from './core/ocr.ts'

const worker = new Worker(new URL('./worker.ts', import.meta.url), { type: 'module' })
const waiting = new Map<number, { ok: (f: Fields) => void; no: (e: Error) => void }>()
let next = 1
const ready = new Promise<void>((ok, no) => {
  worker.onmessage = ({ data }) => {
    if (data.ready) ok()
    const w = waiting.get(data.id)
    if (w) { waiting.delete(data.id); data.error ? w.no(new Error(data.error)) : w.ok(data.fields) } else if (data.error) no(new Error(data.error))
  }
})
ready.catch(() => {})
let started = false
/** Loads the 11 MB reading models. Called once the list is on screen, so on a slow link the list comes first. */
export function prepare() {
  if (!started) { started = true; worker.postMessage({ models: ['det', 'rec'].map(m => new URL(`models/${m}.onnx`, document.baseURI).href) }) }
  return ready
}

export const readPhoto = (img: Img) => new Promise<Fields>((ok, no) => { void prepare(); const id = next++; waiting.set(id, { ok, no }); worker.postMessage({ id, img }) })
