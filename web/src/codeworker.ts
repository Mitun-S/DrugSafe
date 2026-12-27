// Reads and draws QR and Data Matrix codes away from the screen. The code reader is our own file: nothing is fetched from outside.
import { prepareZXingModule, readBarcodes, writeBarcode } from 'zxing-wasm/full'
import wasm from 'zxing-wasm/full/zxing_full.wasm?url'

prepareZXingModule({ overrides: { locateFile: (p: string, at: string) => (p.endsWith('.wasm') ? new URL(wasm, self.location.href).href : at + p) } })

self.onmessage = async ({ data: { id, img, frames, draw } }: MessageEvent<{ id: number; img?: ImageData; frames?: boolean; draw?: Uint8Array }>) => {
  try {
    if (draw) {
      const o = await writeBarcode(draw, { format: 'QRCode', ecLevel: 'L' })
      if (o.error) throw new Error(o.error)
      return self.postMessage({ id, out: { size: o.symbol.width, dots: o.symbol.data } })
    }
    const found = await readBarcodes(img!, frames ? { formats: ['QRCode'], maxNumberOfSymbols: 1, tryInvert: false, tryRotate: true, tryHarder: false } : { formats: ['QRCode', 'DataMatrix', 'Code128'], maxNumberOfSymbols: 4 })
    self.postMessage({ id, out: found.filter(r => r.isValid).map(r => ({ format: String(r.format), text: r.text, bytes: r.bytes, gs1: r.contentType === 'GS1' })) })
  } catch (e) { self.postMessage({ id, error: String(e) }) }
}
