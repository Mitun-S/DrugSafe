// Load the signed lists, take updates, and re-check the shelf whenever the list changes.
import { merge, open, type Ledger, type Manifest } from './core/pack.ts'
import type { Ban, BanFile } from './core/bans.ts'
import { decide } from './core/verdict.ts'
import { kv, shelf, type Entry } from './store.ts'

const at = (f: string) => new URL(`ledger/${f}`, document.baseURI).href
const manifest = async (): Promise<Manifest> => (await fetch(at('manifest.json'))).json()

async function load(names: string[], man: Manifest): Promise<Ledger> {
  const use = man.files.filter(f => names.includes(f.file))
  return merge(await Promise.all(use.map(async f => open(new Uint8Array(await (await fetch(at(f.file))).arrayBuffer()), f.sig))))
}
/** The signed file of banned combinations. */
export async function banNotices(): Promise<Ban[]> {
  const get = (f: string) => fetch(new URL(`data/${f}`, document.baseURI).href)
  const [raw, sig] = await Promise.all([get('fdc.json').then(r => r.arrayBuffer()), get('fdc.sig').then(r => r.text())])
  return (await open<BanFile>(new Uint8Array(raw), sig.trim())).rows
}
/** The newest month among the list files on this phone. */
export const newest = async () => (await manifest()).files.at(-1)!.month
export async function start(): Promise<Ledger> {
  const man = await manifest()
  let names = await kv.get<string[]>('lists')
  if (!names || !names.some(n => man.files.some(f => f.file === n && f.file.startsWith('base')))) { names = man.files.map(f => f.file); await kv.set('lists', names) }
  return load(names, man)
}
/** Take every list file on offer. Returns the packs on the shelf that the new list names. */
export async function update(): Promise<{ ledger: Ledger; added: number; found: Entry[] }> {
  const man = await manifest(), before = (await kv.get<string[]>('lists')) ?? [], names = man.files.map(f => f.file)
  const ledger = await load(names, man)
  await kv.set('lists', names)
  return { ledger, added: man.files.filter(f => !before.includes(f.file)).reduce((n, f) => n + f.rows, 0), found: await recheck(ledger) }
}
export async function recheck(ledger: Ledger): Promise<Entry[]> {
  const found: Entry[] = []
  for (const e of await shelf.all()) {
    if (e.checkedTo === ledger.month || !e.batch) continue
    const v = decide({ batches: [e.batch], exp: e.exp, text: e.text }, ledger.rows)
    const rank = { UNREAD: 0, NOT_LISTED: 0, NEAR: 1, MATCH: 2 }, worse = rank[v.answer] > rank[e.answer]
    const now = { ...e, checkedTo: ledger.month, ...(worse ? { answer: v.answer, rowId: v.best!.row.id, foundLater: ledger.month, foundAt: new Date().toISOString() } : {}) }
    await shelf.put(now)
    if (worse) found.push(now)
  }
  return found
}
/** For practice and the demo: drop the newest update and use the list from the month before. */
export async function goBack(): Promise<Ledger> {
  const man = await manifest(), names = man.files.slice(0, -1).map(f => f.file)
  await kv.set('lists', names)
  const ledger = await load(names, man)
  for (const e of await shelf.all()) if (e.checkedTo > ledger.month) {
    const v = decide({ batches: [e.batch], exp: e.exp, text: e.text }, ledger.rows)
    await shelf.put({ ...e, checkedTo: ledger.month, answer: v.answer, rowId: v.best?.row.id ?? '', foundLater: undefined, foundAt: undefined, steps: undefined })
  }
  return ledger
}
/** Change one byte of a real list and try to open it. Resolves true when it is refused. */
export async function tamper(): Promise<boolean> {
  const f = (await manifest()).files.at(-1)!, raw = new Uint8Array(await (await fetch(at(f.file))).arrayBuffer())
  raw[Math.floor(raw.length / 2)] ^= 1
  return open(raw, f.sig).then(() => false, () => true)
}
