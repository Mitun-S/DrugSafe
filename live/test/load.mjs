// The page's code in Node, with the app's own lists and models.
import { readFileSync } from 'node:fs'
import sharp from 'sharp'
import * as ort from 'onnxruntime-web'
import { bring } from '#platform'

const root = new URL('../../', import.meta.url)
const text = (p) => readFileSync(new URL(p, root), 'utf8'); const raw = (p) => new Int8Array(readFileSync(new URL(p, root)))
for (const f of ['care.json', 'names.txt', 'weights.json', 'medicines.txt', 'bans.json', 'dangers.json']) bring(f, text(`brain/src/main/resources/${f}`))
bring('letters.txt', text('reader/src/main/resources/letters.txt'))
const { Engine } = await import('#engine')
ort.env.wasm.numThreads = 1
const open = (n) => ort.InferenceSession.create(new Uint8Array(readFileSync(new URL(`app/src/main/assets/models/${n}.onnx`, root))), { executionProviders: ['wasm'], graphOptimizationLevel: 'all' })
const models = { find: await open('det'), spell: await open('rec') }
const run = async (m, x, w, h) => (await models[m].run({ [models[m].inputNames[0]]: new ort.Tensor('float32', x, [1, 3, h, w]) }))[models[m].outputNames[0]].data
const t0 = Date.now(); export const engine = new Engine(raw('app/src/main/assets/lists/manifest.json'), (n) => raw(`app/src/main/assets/lists/${n}`), run)
console.log(`lists of ${engine.month}, ${engine.size} rows, opened in ${Date.now() - t0} ms`)
/** A picture as the browser would give it. */
export async function picture(file) {
  const { data, info } = await sharp(file instanceof URL ? readFileSync(file) : file).ensureAlpha().raw().toBuffer({ resolveWithObject: true })
  return { dots: new Int8Array(data.buffer, data.byteOffset, data.length), w: info.width, h: info.height }
}
