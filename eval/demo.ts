// The six demo photos must keep their answers after any change to reading or matching.
//   node eval/demo.ts
import { readFileSync, readdirSync } from 'node:fs'
import { createRequire } from 'node:module'
import { pathToFileURL } from 'node:url'
import { Reader } from '../web/src/core/ocr.ts'
import { pickFields } from '../web/src/core/fields.ts'
import { merge } from '../web/src/core/pack.ts'
import type { Row } from '../web/src/core/score.ts'
import { decide } from '../web/src/core/verdict.ts'
import { WEIGHTS } from '../web/src/core/weights.ts'

const need = createRequire(new URL('../web/package.json', import.meta.url))
const sharp = need('sharp')
const ort = await import(new URL('../web/node_modules/onnxruntime-web/dist/ort.wasm.bundle.min.mjs', import.meta.url).href)
ort.env.wasm.numThreads = 1
ort.env.logLevel = 'error'
const web = new URL('../web/public/', import.meta.url), lists = new URL('ledger/', web)
const all: Row[] = merge(readdirSync(lists).filter(f => /^(base|update)-/.test(f)).map(f => JSON.parse(readFileSync(new URL(f, lists), 'utf8')))).rows
const reader = await Reader.load(ort, readFileSync(new URL('models/det.onnx', web)), readFileSync(new URL('models/rec.onnx', web)))
const dir = new URL('../demo/', import.meta.url), WANT = { 1: 'MATCH', 2: 'MATCH', 3: 'NOT_LISTED', 4: 'NOT_LISTED', 5: 'NOT_LISTED', 6: 'NEAR' } as Record<string, string>
let wrong = 0
for (const file of readdirSync(dir).filter(f => f.endsWith('.jpg')).sort()) {
  const { data, info } = await sharp(readFileSync(new URL(file, dir))).ensureAlpha().raw().toBuffer({ resolveWithObject: true })
  const f = pickFields(await reader.read({ data, width: info.width, height: info.height })), v = decide(f, all, WEIGHTS, f.spots)
  if (v.answer !== WANT[file[0]]) wrong++
  console.log(v.answer === WANT[file[0]] ? 'right' : 'WRONG', file, v.answer, f.batches.join(), v.best?.row.batch ?? '')
}
process.exit(wrong ? 1 : 0)
