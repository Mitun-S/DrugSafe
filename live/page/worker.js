// Reads and decides beside the page, so that the page never freezes. Uses the app's code, models and sealed lists.
import * as ort from 'onnxruntime-web/wasm'
import wasm from 'onnxruntime-web/ort-wasm-simd-threaded.wasm?url'
import { prepareZXingModule, readBarcodes } from 'zxing-wasm/reader'
import zxing from 'zxing-wasm/reader/zxing_reader.wasm?url'
import care from '../../brain/src/main/resources/care.json?raw'
import names from '../../brain/src/main/resources/names.txt?raw'
import weights from '../../brain/src/main/resources/weights.json?raw'
import medicines from '../../brain/src/main/resources/medicines.txt?raw'
import bans from '../../brain/src/main/resources/bans.json?raw'
import dangers from '../../brain/src/main/resources/dangers.json?raw'
import letters from '../../reader/src/main/resources/letters.txt?raw'
import { bring } from './platform.js'

const here = (u) => new URL(u, self.location.href).href
let engine, part = 0
const parts = 6
const step = () => postMessage({ part: ++part, parts })
async function bytes(u) { const r = await fetch(u); if (!r.ok) throw new Error(`${u} did not load`); return new Uint8Array(await r.arrayBuffer()) }
const signed = (b) => new Int8Array(b.buffer, b.byteOffset, b.byteLength)

async function open(base) {
  for (const [n, t] of Object.entries({ 'care.json': care, 'names.txt': names, 'weights.json': weights, 'medicines.txt': medicines, 'bans.json': bans, 'dangers.json': dangers, 'letters.txt': letters })) bring(n, t)
  ort.env.wasm.numThreads = 1 // more need a browser setting that this address cannot give
  ort.env.wasm.wasmPaths = { wasm: here(wasm) }
  prepareZXingModule({ overrides: { locateFile: () => here(zxing) }, fireImmediately: true })
  const { Engine } = await import('#engine'); step()
  const manifest = await bytes(`${base}lists/manifest.json`); const files = {}
  for (const { file } of JSON.parse(new TextDecoder().decode(manifest)).files) files[file] = signed(await bytes(`${base}lists/${file}`))
  step()
  const models = {}
  for (const [k, f] of [['find', 'det'], ['spell', 'rec']]) { models[k] = await ort.InferenceSession.create(await bytes(`${base}models/${f}.onnx`), { executionProviders: ['wasm'], graphOptimizationLevel: 'all' }); step() }
  const run = async (m, x, w, h) => (await models[m].run({ [models[m].inputNames[0]]: new ort.Tensor('float32', x, [1, 3, h, w]) }))[models[m].outputNames[0]].data
  engine = new Engine(signed(manifest), (n) => files[n], run); step() // stops here if a seal is wrong
  const c = new OffscreenCanvas(640, 480).getContext('2d').getImageData(0, 0, 640, 480) // the first run is slow, so it is done before anyone waits
  await engine.photo(new Int8Array(c.data.buffer), 640, 480, [], 4000); step()
  return { month: engine.month, before: engine.monthBefore, size: engine.size, newest: engine.newest() }
}
const codes = async (image) => { try { return (await readBarcodes(image, { formats: ['QRCode', 'DataMatrix', 'Code128'], maxNumberOfSymbols: 4 })).map((c) => c.text).filter(Boolean) } catch { return [] } }

const can = {
  open,
  look: async (image) => engine.look(new Int8Array(image.data.buffer), image.width, image.height, await codes(image)),
  more: () => engine.more(),
  hold: (today) => engine.hold(today),
  edit: (id, name, batch, exp, parts) => engine.edit(id, name, batch, exp, parts),
  photo: async (image) => engine.photo(new Int8Array(image.data.buffer), image.width, image.height, await codes(image), 20000),
  next: () => engine.next(),
  typed: (batch, name, exp) => engine.typed(batch, name, exp),
  find: (text) => engine.find(text),
  stock: (file, today) => engine.stock(signed(new Uint8Array(file)), today),
  start: (today, old) => engine.start(today, old),
  ready: () => engine.ready(),
  drop: (id) => engine.drop(id),
  box: (today, old, child) => engine.box(today, old, child),
  card: (today) => engine.card(today),
  forShop: (id) => engine.forShop(id),
  bill: async (image) => engine.bill(new Int8Array(image.data.buffer), image.width, image.height),
  keep: (chosen, today) => engine.keep(chosen, today),
  sheet: async (image) => engine.sheet(new Int8Array(image.data.buffer), image.width, image.height),
  names: (typed) => engine.names(typed),
  asks: (lines, today) => engine.asks(lines, today),
  care: (id, taken) => engine.care(id, taken),
}
let line = Promise.resolve() // one question at a time
onmessage = ({ data: { id, ask, with: all } }) => { line = line.then(async () => { try { postMessage({ id, answer: await can[ask](...all) }) } catch (e) { postMessage({ id, error: String(e?.message ?? e) }) } }) }
