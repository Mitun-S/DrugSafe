// Does the page's code give the same answers as the app? Same pictures, same lists, same models, in Node.
//   node test/same.mjs FOLDER [part of]        FOLDER holds pictures and answers.json written by the app's own test
import { readFileSync, existsSync } from 'node:fs'
import * as ort from 'onnxruntime-web'
import { bring } from '#platform'

const root = new URL('../../', import.meta.url)
const text = (p) => readFileSync(new URL(p, root), 'utf8'); const raw = (p) => new Int8Array(readFileSync(new URL(p, root)))
for (const f of ['care.json', 'names.txt', 'weights.json']) bring(f, text(`brain/src/main/resources/${f}`))
bring('letters.txt', text('reader/src/main/resources/letters.txt'))
const { Engine } = await import('#engine')
ort.env.wasm.numThreads = 1
const open = (n) => ort.InferenceSession.create(new Uint8Array(readFileSync(new URL(`app/src/main/assets/models/${n}.onnx`, root))), { executionProviders: ['wasm'], graphOptimizationLevel: 'all' })
const models = { find: await open('det'), spell: await open('rec') }
const run = async (m, x, w, h) => (await models[m].run({ [models[m].inputNames[0]]: new ort.Tensor('float32', x, [1, 3, h, w]) }))[models[m].outputNames[0]].data
const t0 = Date.now(); const engine = new Engine(raw('app/src/main/assets/lists/manifest.json'), (n) => raw(`app/src/main/assets/lists/${n}`), run)
console.log(`lists of ${engine.month}, ${engine.size} rows, opened in ${Date.now() - t0} ms`)

const folder = process.argv[2]; const [part, of] = (process.argv[3] ?? '0/1').split('/').map(Number)
const { default: sharp } = await import('sharp')
const want = existsSync(`${folder}/answers.json`) ? JSON.parse(readFileSync(`${folder}/answers.json`, 'utf8')) : null
const names = want ? Object.keys(want).sort().filter((_, i) => i % of === part) : process.argv.slice(3).filter((a) => !a.includes('/') || existsSync(a))
let same = 0; const times = []
for (const n of names) {
  const { data, info } = await sharp(`${folder}/${n}`).ensureAlpha().raw().toBuffer({ resolveWithObject: true })
  const a = await engine.photo(new Int8Array(data.buffer, data.byteOffset, data.length), info.width, info.height, [], 60000); times.push(a.ms)
  const said = [a.answer, a.batch ?? '', a.exp ?? '', a.row?.id ?? ''].join(' | ')
  if (!want) console.log(n, '->', said, a.ms, 'ms'); else if (said === want[n]) same++; else console.log(`DIFFERENT ${n}\n  app  ${want[n]}\n  page ${said}`)
}
times.sort((a, b) => a - b); console.log(want ? `same answer: ${same} of ${names.length}` : '', `middle ${times[times.length >> 1]} ms, slowest ${times.at(-1)} ms`)
process.exit(want && same < names.length ? 1 : 0)
