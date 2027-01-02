// The guided tour. The sentences are in text.js. The times are those of docs/SHOT_LIST.md; they are set again when the film is cut.
import shop from '../../demo/shop_test.csv?url'

export const film = '' // the public link, once the film is uploaded
export const code = 'https://github.com/Mitun-S/DrugSafe'
/** In the order of the film. What is not in the film comes last. */
export const steps = [['start', '0:00'], ['round', '0:52'], ['new-list', '2:20'], ['bill', '2:45'], ['paper'], ['match', '3:00'], ['near', '3:06'], ['taken', '3:15'], ['shop', '3:32'], ['aside', '3:40'], ['proof', '3:48'], ['batch'], ['search'], ['install']].map(([id, film]) => ({ id, film }))
const demo = {
  match: new URL('../../demo/box/1_coldrif.jpg', import.meta.url).href,
  near: new URL('../../demo/6_one_character_away.jpg', import.meta.url).href,
}
const whole = [demo.match,
  new URL('../../demo/box/2_ciszole.jpg', import.meta.url).href, new URL('../../demo/box/3_cold.jpg', import.meta.url).href, new URL('../../demo/box/4_fever.jpg', import.meta.url).href,
  new URL('../../demo/box/5_blood.jpg', import.meta.url).href, new URL('../../demo/box/6_heart.jpg', import.meta.url).href, new URL('../../demo/box/7_stomach.jpg', import.meta.url).href]
const paper = new URL('../../demo/box/bill.jpg', import.meta.url).href
const hand = new URL('../../demo/box/prescription.jpg', import.meta.url).href
/** Every feature in its own section, as in the menu of the app. */
export const sections = [['g_check', ['match', 'near', 'search', 'batch']], ['g_doctor', ['paper']], ['g_home', ['round', 'new-list', 'bill']], ['g_help', ['taken']], ['g_lists', ['shop', 'aside']]]
export const scanned = Object.keys(demo)
/** All samples come at once, so that every step works after the network is gone. */
export async function samples() {
  const get = async (u) => { const r = await fetch(u); if (!r.ok) throw new Error('a sample did not load'); return r }
  const picture = async (u) => URL.createObjectURL(await (await get(u)).blob())
  const packs = Object.fromEntries(await Promise.all(scanned.map(async (k) => [k, await picture(demo[k])])))
  return { packs, whole: await Promise.all(whole.map(picture)), bill: await picture(paper), paper: await picture(hand), shop: await (await get(shop)).arrayBuffer() }
}
