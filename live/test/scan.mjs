// The scan that never ends, in the page's code: each demo pack is shown like a camera picture, one after the other without a tap.
import { engine, picture } from './load.mjs'
const want = { '1_listed_coldrif': 'MATCH', '2_listed_worn': 'MATCH', '6_one_character_away': 'NEAR', '3_not_listed': 'NOT_LISTED', '4_not_listed': 'NOT_LISTED', '5_not_listed': 'NOT_LISTED' }
let wrong = 0
for (const [n, w] of Object.entries(want)) {
  const p = await picture(new URL(`../../demo/${n}.jpg`, import.meta.url)); const t = Date.now(); let said, looks = 0, marks = 0
  while (!said && Date.now() - t < 15_000) { const now = await engine.look(p.dots, p.w, p.h, []); looks++; if (now?.marks) marks = now.marks.length; if (now?.done) said = now.done }
  // the answer stays: more pictures of the same pack never make it weaker or take it away
  const order = ['NOT_LISTED', 'NEAR', 'MATCH']; let weaker = false
  for (let i = 0; said && i < 4; i++) { const now = await engine.look(p.dots, p.w, p.h, []); if (now?.rests) break; if (now && order.indexOf(now.done?.answer) < order.indexOf(said.answer)) weaker = true }
  const ok = said?.answer === w && !weaker && marks > 0
  if (!ok) wrong++
  console.log(ok ? 'ok   ' : 'WRONG', n, said?.answer, said?.batch, said?.ask ?? '', `${looks} pictures, ${Date.now() - t} ms, ${marks} places marked`, weaker ? 'the answer got weaker' : ''); engine.next()
}
process.exit(wrong ? 1 : 0)
