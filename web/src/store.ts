// What the phone remembers: the shelf, and which list files are in use. Nothing leaves the phone.
import type { Answer } from './core/verdict.ts'

export type Entry = {
  id: number; at: string; name: string; batch: string; exp: string; text: string; photo: string
  answer: Answer; rowId: string; listMonth: string; checkedTo: string
  /** Set when an update, not the first scan, found this pack. */
  foundLater?: string
  foundAt?: string
  /** From the made-up shop, so it is never shared as a real case. */
  practice?: boolean
  /** When each recall step was marked, as ISO times. */
  steps?: { aside?: string; told?: string; back?: string }
  record?: { held: string; sold: string; from: string; setAside: string; told: string; returned: string; note: string }
}
const db = new Promise<IDBDatabase>((ok, no) => {
  const r = indexedDB.open('drugsafe', 1)
  r.onupgradeneeded = () => { r.result.createObjectStore('shelf', { keyPath: 'id' }); r.result.createObjectStore('kv') }
  r.onsuccess = () => ok(r.result); r.onerror = () => no(r.error)
})
async function run<T>(name: string, mode: IDBTransactionMode, f: (s: IDBObjectStore) => IDBRequest<T>): Promise<T> {
  const s = (await db).transaction(name, mode).objectStore(name)
  return new Promise((ok, no) => { const r = f(s); r.onsuccess = () => ok(r.result); r.onerror = () => no(r.error) })
}
export const shelf = {
  all: async () => (await run<Entry[]>('shelf', 'readonly', s => s.getAll())).reverse(),
  put: (e: Entry) => run('shelf', 'readwrite', s => s.put(e)),
  drop: (id: number) => run('shelf', 'readwrite', s => s.delete(id)),
}
export const kv = {
  get: <T,>(k: string) => run<T | undefined>('kv', 'readonly', s => s.get(k)),
  set: (k: string, v: unknown) => run('kv', 'readwrite', s => s.put(v, k)),
}
