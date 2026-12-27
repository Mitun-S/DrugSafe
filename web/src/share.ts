// Sharing recall cases with a recall server. Off until the shop turns it on. What is sent is worked out from the
// cases on this phone each time, so nothing is lost offline and sending twice changes nothing.
import { kv, shelf, type Entry } from './store.ts'

export type Share = { key: string; name: string; madeUp: boolean; on: boolean; last: string }
export type State = { waiting: number; problem: '' | 'offline' | 'key' | 'server' }
type Sent = Record<string, string>
const at = (p: string) => new URL(`api/${p}`, document.baseURI).href

async function ask(path: string, key: string, body?: unknown) {
  const r = await fetch(at(path), { method: body ? 'POST' : 'GET', headers: { 'X-Key': key, ...(body ? { 'Content-Type': 'application/json' } : {}) }, body: body ? JSON.stringify(body) : undefined, signal: AbortSignal.timeout(15_000) }).catch(() => { throw new Error('offline') })
  if (r.status === 401 || r.status === 403) throw new Error('key')
  if (!r.ok || !r.headers.get('content-type')?.includes('json')) throw new Error('server')
  return r.json()
}
const clean = (s: string, n: number) => s.replace(/\p{C}/gu, ' ').trim().slice(0, n)
/** Exactly what leaves the phone for one case. No photo, no text read from the pack, no other stock. */
export function finding(e: Entry) {
  const held = parseInt(e.record?.held ?? '', 10), s = e.steps ?? {}
  return {
    client_id: String(e.id), row_id: e.rowId, batch: clean(e.batch, 40), exp: /^20\d\d-(0[1-9]|1[0-2])$/.test(e.exp) ? e.exp : '', answer: e.answer as 'MATCH' | 'NEAR', found_at: e.foundAt ?? e.at,
    held: held >= 0 && held <= 1e6 ? held : null, supplier: clean(e.record?.from ?? '', 80), steps: { aside: s.aside ?? null, told: s.told ?? null, back: s.back ?? null },
  }
}
/** Practice cases go only to a server that knows this shop is made up. */
export const toShare = (entries: Entry[], madeUp: boolean) => entries.filter(e => (e.answer === 'MATCH' || e.answer === 'NEAR') && e.rowId && e.batch && (madeUp || !e.practice))

export const current = () => kv.get<Share>('share')
export async function turnOn(key: string): Promise<Share> {
  const me = await ask('me', key.trim())
  if (me.role !== 'shop') throw new Error('key')
  const old = await current(), s: Share = { key: key.trim(), name: me.name, madeUp: me.made_up, on: true, last: '' }
  if (old?.key !== s.key) await kv.set('sent', {})
  await kv.set('share', s)
  return s
}
export async function turnOff(): Promise<Share | undefined> {
  const s = await current()
  if (s) await kv.set('share', { ...s, on: false })
  return s && { ...s, on: false }
}
async function waiting(s: Share) {
  const sent = (await kv.get<Sent>('sent')) ?? {}, now = toShare(await shelf.all(), s.madeUp).map(finding), here = new Set(now.map(f => f.client_id))
  const gone = Object.keys(sent).filter(id => !here.has(id)).map(id => ({ ...(JSON.parse(sent[id]) as ReturnType<typeof finding>), gone: true })) // removed on the phone, so withdrawn on the server
  return { sent, items: [...now.filter(f => sent[f.client_id] !== JSON.stringify(f)), ...gone] }
}
let turn: Promise<unknown> = Promise.resolve()
/** Send what changed. One at a time. */
export const sync = (): Promise<State | null> => { const next = turn.then(send); turn = next.catch(() => {}); return next }
async function send(): Promise<State | null> {
  const s = await current()
  if (!s?.on) return null
  const { sent, items } = await waiting(s)
  let left = items.length
  try {
    for (let i = 0; i < items.length; i += 100) {
      const part = items.slice(i, i + 100), out = await ask('stock', s.key, { findings: part }) as { findings: { client_id: string; result: string }[] }
      const kept = new Set(out.findings.filter(f => f.result !== 'unknown_row').map(f => f.client_id)) // the server's list is older: try again later
      for (const f of part) if (kept.has(f.client_id)) { if ('gone' in f) delete sent[f.client_id]; else sent[f.client_id] = JSON.stringify(f); left-- }
      await kv.set('sent', sent)
    }
    const now = await current() // it may have been turned off while sending
    if (now?.on && now.key === s.key) await kv.set('share', { ...now, last: new Date().toISOString() })
    return { waiting: left, problem: '' }
  } catch (e) { return { waiting: left, problem: (e as Error).message as State['problem'] } }
}
