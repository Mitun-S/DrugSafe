// Does the page's code give the same answers as the app? Same pictures, same lists, same models, in Node.
//   node test/same.mjs FOLDER [part of]        FOLDER holds pictures and answers.json written by the app's own test
import { readFileSync, existsSync } from 'node:fs'
import { engine, picture } from './load.mjs'

const folder = process.argv[2]; const [part, of] = (process.argv[3] ?? '0/1').split('/').map(Number)
const want = existsSync(`${folder}/answers.json`) ? JSON.parse(readFileSync(`${folder}/answers.json`, 'utf8')) : null
const names = want ? Object.keys(want).sort().filter((_, i) => i % of === part) : process.argv.slice(3).filter((a) => !a.includes('/') || existsSync(a))
let same = 0; const times = []
for (const n of names) {
  const p = await picture(`${folder}/${n}`)
  const a = await engine.photo(p.dots, p.w, p.h, [], 60000); times.push(a.ms)
  const said = [a.answer, a.batch ?? '', a.exp ?? '', a.row?.id ?? ''].join(' | ')
  if (!want) console.log(n, '->', said, a.ms, 'ms'); else if (said === want[n]) same++; else console.log(`DIFFERENT ${n}\n  app  ${want[n]}\n  page ${said}`)
}
times.sort((a, b) => a - b); console.log(want ? `same answer: ${same} of ${names.length}` : '', `middle ${times[times.length >> 1]} ms, slowest ${times.at(-1)} ms`)
process.exit(want && same < names.length ? 1 : 0)
