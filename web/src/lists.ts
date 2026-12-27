// Load the signed lists, take updates, and re-check the shelf whenever the list changes.
import { merge, open, type Ledger, type ListFile, type Manifest } from './core/pack.ts'
import { newer, unwrap, wrap, type Signed } from './core/relay.ts'
import type { Ban, BanFile } from './core/bans.ts'
import { decide } from './core/verdict.ts'
import { kv, shelf, type Entry } from './store.ts'

const at = (f: string) => new URL(`ledger/${f}`, document.baseURI).href
const manifest = async (): Promise<Manifest> => (await fetch(at('manifest.json'))).json()

async function load(names: string[], man: Manifest): Promise<Ledger> {
  const use = man.files.filter(f => names.includes(f.file)), got = await taken(names)
  return merge([...await Promise.all(use.map(async f => open(await bytes(f.file), f.sig))), ...await Promise.all(got.map(f => open<ListFile>(f.raw, f.sig)))])
}
const bytes = async (file: string) => new Uint8Array(await (await fetch(at(file))).arrayBuffer())
/** Lists that came from another phone, kept as the exact signed bytes and checked again at every start. */
const GOT = 'phone:'
async function taken(names: string[]): Promise<Signed[]> {
  return ((await kv.get<Signed[]>('taken')) ?? []).filter(f => names.includes(GOT + f.month))
}
/** The files to use when the app's own set has changed: all of them, and any newer ones taken from a phone. */
const every = async (man: Manifest) => [...man.files.map(f => f.file), ...((await kv.get<Signed[]>('taken')) ?? []).filter(f => f.month > man.files.at(-1)!.month).map(f => GOT + f.month)]

/** The monthly updates this phone holds, ready to pass on. Null when it holds only the first big list. */
export async function give(ledger: Ledger): Promise<Uint8Array | null> {
  const names = (await kv.get<string[]>('lists')) ?? [], man = await manifest()
  const own = await Promise.all(man.files.filter(f => names.includes(f.file) && !f.file.startsWith('base')).map(async f => ({ month: f.month, sig: f.sig, raw: await bytes(f.file) })))
  const files = [...own, ...await taken(names)].filter(f => f.month <= ledger.month).sort((a, b) => a.month.localeCompare(b.month))
  return files.length ? wrap(files) : null
}
/** Take lists from another phone. Throws BAD_SIGNATURE, NOT_A_LIST, OLD or GAP and then changes nothing. */
export async function receive(packet: Uint8Array, have: Ledger): Promise<{ ledger: Ledger; added: number; found: Entry[] }> {
  const use = newer(await unwrap(packet), have.month), months = use.map(f => f.month)
  const names = ((await kv.get<string[]>('lists')) ?? []).filter(n => !months.includes(n.slice(GOT.length)))
  const old = ((await kv.get<Signed[]>('taken')) ?? []).filter(f => !months.includes(f.month))
  await kv.set('taken', [...old, ...use.map(({ month, sig, raw }) => ({ month, sig, raw }))])
  const now = [...names, ...months.map(m => GOT + m)], ledger = await load(now, await manifest())
  await kv.set('lists', now)
  return { ledger, added: use.reduce((n, f) => n + f.file.rows.length, 0), found: await recheck(ledger) }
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
  if (!names || !names.some(n => man.files.some(f => f.file === n && f.file.startsWith('base')))) { names = await every(man); await kv.set('lists', names) }
  return load(names, man).catch(async () => { names = man.files.map(f => f.file); const l = await load(names, man); await kv.set('lists', names); return l }) // a damaged taken list is dropped
}
/** Take every list file on offer. Returns the packs on the shelf that the new list names. */
export async function update(): Promise<{ ledger: Ledger; added: number; found: Entry[] }> {
  const man = await manifest(), before = (await kv.get<string[]>('lists')) ?? [], names = await every(man)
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
