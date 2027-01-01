// The scan that never ends, in the page's code: each demo pack is shown like a camera picture, one after the other without a tap.
import { readFileSync } from 'node:fs'
import { engine, picture } from './load.mjs'
const want = { '1_listed_coldrif': 'MATCH', '2_listed_worn': 'MATCH', '6_one_character_away': 'NEAR', '3_not_listed': 'NOT_LISTED', '4_not_listed': 'NOT_LISTED', '5_not_listed': 'NOT_LISTED' }
let wrong = 0
for (const [n, w] of Object.entries(want)) {
  const p = await picture(new URL(`../../demo/${n}.jpg`, import.meta.url)); const t = Date.now(); let said, looks = 0, boxes = 0
  while (!said && looks < 12) { const now = await engine.look(p.dots, p.w, p.h, [], (b) => (boxes = b.length)); looks++; if (now?.done) said = now.done }
  if (said?.answer !== w) wrong++
  console.log(said?.answer === w ? 'ok   ' : 'WRONG', n, said?.answer, said?.batch, said?.ask ?? '', `${looks} pictures, ${Date.now() - t} ms, ${boxes} lines found`); engine.next()
}
process.exit(wrong ? 1 : 0)
