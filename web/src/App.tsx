import { useCallback, useEffect, useState } from 'react'
import type { Ledger } from './core/pack.ts'
import type { Fields } from './core/fields.ts'
import type { Pack } from './core/score.ts'
import { decide, type Verdict } from './core/verdict.ts'
import { month, T, type Lang } from './i18n.ts'
import { recheck, start } from './lists.ts'
import { kv, shelf, type Entry } from './store.ts'
import { About } from './screens/About.tsx'
import { Record } from './screens/Record.tsx'
import { Scan } from './screens/Scan.tsx'
import { Shelf } from './screens/Shelf.tsx'
import { VerdictScreen } from './screens/Verdict.tsx'

export type Result = { pack: Pack & Partial<Fields>; verdict: Verdict; seconds: number; photo: string; crop: string }
type View = 'scan' | 'shelf' | 'about'

export function App() {
  const [lang, setLang] = useState<Lang>(() => (localStorage.lang === 'ta' ? 'ta' : 'en'))
  const [view, setView] = useState<View>('scan')
  const [ledger, setLedger] = useState<Ledger | null>(null)
  const [error, setError] = useState('')
  const [result, setResult] = useState<Result | null>(null)
  const [entries, setEntries] = useState<Entry[]>([])
  const [record, setRecord] = useState<Entry | null>(null)
  const [found, setFound] = useState<Entry[]>([])
  const w = T[lang]
  const reload = useCallback(async () => setEntries(await shelf.all()), [])
  useEffect(() => { start().then(async l => { setLedger(l); setFound(await recheck(l)); await reload() }).catch(e => setError(String(e.message ?? e))) }, [reload])
  useEffect(() => { localStorage.lang = lang; document.documentElement.lang = lang }, [lang])

  function check(pack: Result['pack'], seconds: number, photo = '', crop = '') {
    if (ledger) setResult({ pack, seconds, photo, crop, verdict: decide(pack, ledger.rows, undefined, pack.spots) })
  }
  async function keep(r: Result): Promise<Entry> {
    const b = r.verdict.best
    const e: Entry = {
      id: Date.now(), at: new Date().toISOString(), name: b?.row.brand || b?.row.product || r.pack.text.slice(0, 40), batch: b?.read || r.pack.batches[0] || '', exp: r.pack.exp, text: r.pack.text,
      photo: r.crop, answer: r.verdict.answer, rowId: b?.row.id ?? '', listMonth: ledger!.month, checkedTo: ledger!.month,
    }
    await shelf.put(e); await reload()
    return e
  }
  const late = ledger && Date.now() - new Date(+ledger.month.slice(0, 4), +ledger.month.slice(5), 1).getTime() > 35 * 864e5
  const go = (v: View) => { setResult(null); setRecord(null); setView(v) }

  return <div className="app">
    <header className="top">
      <strong>DrugSafe-Link</strong>
      {ledger && <span className="upto">{w.month} {month(ledger.month, lang)}</span>}
      <button className="lang" onClick={() => setLang(lang === 'en' ? 'ta' : 'en')} lang={lang === 'en' ? 'ta' : 'en'}>{lang === 'en' ? 'தமிழ்' : 'English'}</button>
    </header>
    {error && <p className="notice bad" role="alert">{error === 'BAD_SIGNATURE' ? w.refused : error}</p>}
    {late && <p className="notice">{w.old}</p>}
    {found.length > 0 && !record && <button className="notice bad" onClick={() => { go('shelf'); setFound([]) }}>{found.length} {w.foundNow}</button>}
    <main>
      {record && ledger ? <Record entry={record} row={ledger.rows.find(r => r.id === record.rowId)} w={w} lang={lang} done={async () => { await reload(); go('shelf') }} />
        : result && ledger ? <VerdictScreen key={result.pack.batches.join()} result={result} ledger={ledger} w={w} lang={lang} keep={keep} record={async r => setRecord(await keep(r))} again={() => go('scan')} />
        : view === 'scan' ? <Scan w={w} ready={!!ledger} check={check} />
        : view === 'shelf' ? <Shelf entries={entries} w={w} lang={lang} open={setRecord} drop={async id => { await shelf.drop(id); await reload() }} />
        : ledger && <About ledger={ledger} w={w} lang={lang} changed={async (l, f) => { setLedger(l); setFound(f); await reload() }} />}
    </main>
    <nav>{(['scan', 'shelf', 'about'] as const).map(v => <button key={v} aria-current={view === v && !record ? 'page' : undefined} onClick={() => go(v)}>{w[v]}{v === 'shelf' && entries.length > 0 && <i>{entries.length}</i>}</button>)}</nav>
  </div>
}
export { kv }
