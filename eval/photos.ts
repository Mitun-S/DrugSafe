// Read a folder of pack photos and score the whole path from picture to verdict.
//   node eval/photos.ts data/raw/packs_tune [from] [to]
import { readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { pathToFileURL } from 'node:url'
import { Reader } from '../web/src/core/ocr.ts'
import { pickFields } from '../web/src/core/fields.ts'
import { merge } from '../web/src/core/pack.ts'
import { norm, type Row } from '../web/src/core/score.ts'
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
const [dir, a = '0', b = '9999'] = process.argv.slice(2)
type Meta = { file: string; id: string; printed: string; exp: string; want: 'listed' | 'sister'; worn: boolean }
const meta: Meta[] = JSON.parse(readFileSync(`${dir}/packs.json`, 'utf8')).slice(+a, +b).filter((m: Meta) => !process.env.ONLY || process.env.ONLY.includes(m.file.slice(0, 3)))
const out: unknown[] = [] // set ONLY=001,011 to read just those
for (const m of meta) {
  const { data, info } = await sharp(`${dir}/${m.file}`).ensureAlpha().raw().toBuffer({ resolveWithObject: true })
  const t = performance.now()
  const lines = await reader.read({ data, width: info.width, height: info.height })
  const f = pickFields(lines)
  const plain = decide(f, all), pic = decide(f, all, WEIGHTS, f.spots), ms = Math.round(performance.now() - t)
  out.push({ ...m, read: f.batches[0] ?? '', labelled: f.labelled, expRead: f.exp, readOk: f.batches.some(x => norm(x) === norm(m.printed)), plain: plain.answer, pic: pic.answer,
    right: pic.best?.row.id === m.id, margin: pic.best?.margin?.toFixed(2), lines: lines.length, ms, text: f.text.slice(0, 160) })
}
writeFileSync(process.env.OUT ?? `${dir}/out_${process.env.ONLY ? 'z' : a}.json`, JSON.stringify(out))
