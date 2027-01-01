// The guided tour. Each step says what to do, what should happen and where the film shows the same.
// "film" is the time in docs/SHOT_LIST.md; it is set again when the film is cut.
import shop from '../../demo/shop_test.csv?url'

export const film = '' // the public link, once the film is uploaded
export const code = 'https://github.com/Mitun-S/DrugSafe'
export const steps = [
  { id: 'start', name: 'Start', title: 'The guard for your medicine box', film: '0:00' },
  { id: 'round', name: 'Whole box', title: 'Show your medicines once', todo: 'Press "Show these 7 packs" and watch. Or use your camera on the medicines you have at home.', see: 'Each pack is counted once, without a question in between. Then one list: what not to take, what to ask about, and why.', film: '0:30' },
  { id: 'new-list', name: 'New list', title: 'A new official list arrives', todo: 'Take the newest list.', see: 'The box is checked again by itself. A pack that was quiet before now says "Do not take".', film: '2:00' },
  { id: 'bill', name: 'Bill', title: 'One photo instead of many packs', todo: 'Press "Read this bill", compare the lines, then add them.', see: 'Name, batch and expiry of each line. What was not read clearly waits for you.', film: '1:35' },
  { id: 'batch', name: 'Find the batch', title: 'Find the batch number', todo: 'Tap the batch number on the drawn pack.', see: 'The page tells you what each line on a pack means.' },
  { id: 'match', name: 'One pack', title: 'Scan one pack that is listed', todo: 'Press "Scan this pack". Or use your camera on a medicine you have.', see: 'The page finds the print, reads it and answers with a red "Match" and the reason why this batch failed.', film: '2:20' },
  { id: 'near', name: 'Near match', title: 'One letter is different', todo: 'Scan this pack. Its code is one letter away from a failed batch.', see: 'An amber "Near match" that marks the letter. It asks for a closer look and accuses nobody.' },
  { id: 'taken', name: 'Already taken', title: 'Somebody already took it', todo: 'Choose when it was taken, then open the card for the doctor.', see: 'What to do now, danger signs, and the numbers to call. Every line names its official page.', film: '2:40' },
  { id: 'search', name: 'Type and search', title: 'No camera? Type it', todo: 'Check the batch that is filled in, or search for a medicine or a maker.', see: 'The same answers as with the camera, and the lines of the official lists.' },
  { id: 'shop', name: 'For shops', title: 'Check a whole shop at once', todo: 'Use the sample stock file, or drop in your own CSV file.', see: 'The listed batches, where they came from, and a note for the return.', film: '3:10' },
  { id: 'aside', name: 'Off the shelf', title: 'From the list to the empty shelf', todo: 'Set the listed batches aside, one after the other.', see: 'What the drug inspector sees changes with each click.', film: '3:20' },
  { id: 'install', name: 'Get the app', title: 'Put it on an Android phone', todo: 'Open this address on the phone and install the file.', see: 'The same answers, faster, with the network off.' },
  { id: 'proof', name: 'Results', title: 'Why believe it?', todo: 'Read the marks, also the missed ones.', see: 'Numbers from the last exam, taken from the file that the tests wrote.', film: '3:42' },
]
const demo = {
  match: new URL('../../demo/box/1_coldrif.jpg', import.meta.url).href,
  near: new URL('../../demo/6_one_character_away.jpg', import.meta.url).href,
}
const whole = [demo.match,
  new URL('../../demo/box/2_ciszole.jpg', import.meta.url).href, new URL('../../demo/box/3_cold.jpg', import.meta.url).href, new URL('../../demo/box/4_fever.jpg', import.meta.url).href,
  new URL('../../demo/box/5_blood.jpg', import.meta.url).href, new URL('../../demo/box/6_heart.jpg', import.meta.url).href, new URL('../../demo/box/7_stomach.jpg', import.meta.url).href]
const paper = new URL('../../demo/box/bill.jpg', import.meta.url).href
export const scanned = Object.keys(demo)
/** All samples come at once, so that every step works after the network is gone. */
export async function samples() {
  const get = async (u) => { const r = await fetch(u); if (!r.ok) throw new Error('a sample did not load'); return r }
  const picture = async (u) => URL.createObjectURL(await (await get(u)).blob())
  const packs = Object.fromEntries(await Promise.all(scanned.map(async (k) => [k, await picture(demo[k])])))
  return { packs, whole: await Promise.all(whole.map(picture)), bill: await picture(paper), shop: await (await get(shop)).arrayBuffer() }
}
