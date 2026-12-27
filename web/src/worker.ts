// Reading runs here so the screen never freezes.
import * as ort from 'onnxruntime-web/wasm'
import wasm from 'onnxruntime-web/ort-wasm-simd-threaded.wasm?url'
import mjs from 'onnxruntime-web/ort-wasm-simd-threaded.mjs?url'
import { Reader, type Img } from './core/ocr.ts'
import { pickFields } from './core/fields.ts'

ort.env.wasm.wasmPaths = { wasm: new URL(wasm, self.location.href).href, mjs: new URL(mjs, self.location.href).href }
ort.env.wasm.numThreads = self.crossOriginIsolated ? Math.min(4, Math.max(1, Math.floor(navigator.hardwareConcurrency / 2))) : 1
ort.env.logLevel = 'error'
let reader: Promise<Reader> | null = null

self.onmessage = async (e: MessageEvent<{ models?: [string, string]; id?: number; img?: Img }>) => {
  const { models, id, img } = e.data
  try {
    if (models) {
      const get = async (u: string) => { const r = await fetch(u); if (!r.ok) throw new Error(u); return new Uint8Array(await r.arrayBuffer()) }
      reader = Promise.all(models.map(get)).then(([d, r]) => Reader.load(ort, d, r))
      await reader
      self.postMessage({ ready: true })
    }
    if (img) {
      const lines = await (await reader!).read(img)
      self.postMessage({ id, fields: { ...pickFields(lines), boxes: lines.map(l => l.quad), size: [img.width, img.height] } })
    }
  } catch (err) { self.postMessage({ id, error: String(err) }) }
}
