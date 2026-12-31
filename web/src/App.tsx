import { ChartNoAxesColumn, ClipboardCheck, House, Info, ScanLine, Store } from 'lucide-react'
import { useCallback, useEffect, useState } from 'react'
import * as stock from './audit.ts'
import type { Ban } from './core/bans.ts'
import type { Fields } from './core/fields.ts'
import type { Ledger } from './core/pack.ts'
import type { Pack, Row } from './core/score.ts'
import { decide, type Verdict } from './core/verdict.ts'
import { fill, month, T, type Lang } from './i18n.ts'
import { banNotices, newest, recheck, start, update } from './lists.ts'
import { inApp } from './phone.ts'
import { prepare } from './reader.ts'
import { sync } from './share.ts'
import { shelf, type Entry } from './store.ts'
import { AuditScreen } from './screens/Audit.tsx'
import { Give, Take } from './screens/Pass.tsx'
import { Home } from './screens/Home.tsx'
import { Radar } from './screens/Radar.tsx'
import { Recalls } from './screens/Recalls.tsx'
import { Record } from './screens/Record.tsx'
import { Scan, Typed, type Start } from './screens/Scan.tsx'
import { Shelf } from './screens/Shelf.tsx'
import { VerdictScreen } from './screens/Verdict.tsx'
import { Speed } from './screens/Speed.tsx'
import { Works } from './screens/Works.tsx'

export type Result = { pack: Pack & Partial<Fields>; verdict: Verdict; seconds: number; photo: string; crop: string }
const VIEWS = ['home', 'scan', 'shop', 'recalls', 'radar', 'works', 'type', 'result', 'record', 'give', 'take', 'speed'] as const
type View = (typeof VIEWS)[number]
const MENU = [['home', House, 'home'], ['scan', ScanLine, 'scan'], ['shop', Store, 'myShop'], ['recalls', ClipboardCheck, 'recalls'], ['radar', ChartNoAxesColumn, 'radar'], ['works', Info, 'info']] as const
const here = (): View => VIEWS.find(v => v === location.hash.slice(1)) ?? 'home'

export function App() {
  const [lang, setLang] = useState<Lang>(() => (localStorage.lang === 'ta' ? 'ta' : 'en'))
  const [at, setAt] = useState<View>(here)
  const [ledger, setLedger] = useState<Ledger | null>(null), [last, setLast] = useState('')
  const [error, setError] = useState('')
  const [result, setResult] = useState<Result | null>(null), [first, setFirst] = useState<Start>({ b: '', e: '', t: '' })
  const [entries, setEntries] = useState<Entry[]>([]), [record, setRecord] = useState<Entry | null>(null), [found, setFound] = useState<Entry[]>([])
  const [audit, setAudit] = useState<stock.Audit | null>(null), [bans, setBans] = useState<Ban[]>([])
  const w = T[lang]
  const reload = useCallback(async () => setEntries(await shelf.all()), [])
  const fail = (e: unknown) => setError(String((e as Error)?.message ?? e))
  useEffect(() => { start().then(async l => { setLedger(l); setLast(await newest()); setFound(await recheck(l)); await reload() }).catch(fail).finally(() => setTimeout(() => { // the list first, then the big files
    void prepare().catch(() => {})
    if (import.meta.env.PROD && !inApp && 'serviceWorker' in navigator) void navigator.serviceWorker.register('./sw.js')
  }, 300)) }, [reload])
  useEffect(() => { stock.saved().then(a => setAudit(a ?? null)).catch(fail); banNotices().then(setBans).catch(fail) }, [])
  // a new list, or going back a month for practice: check the whole stock again
  useEffect(() => { if (ledger && audit && audit.month !== ledger.month) stock.again(audit, ledger, bans).then(setAudit).catch(fail) }, [ledger, audit, bans])
  useEffect(() => { const f = () => void sync().catch(() => {}); f(); const id = setInterval(f, 60_000); addEventListener('online', f); return () => { clearInterval(id); removeEventListener('online', f) } }, [entries]) // does nothing until the shop turns sharing on
  useEffect(() => { localStorage.lang = lang; document.documentElement.lang = lang }, [lang])
  // the address keeps the page, so the phone's back button goes one page back and not out of the app
  useEffect(() => { const f = () => { setAt(here()); scrollTo(0, 0) }; addEventListener('hashchange', f); return () => removeEventListener('hashchange', f) }, [])
  const go = (v: View) => { if (here() === v) setAt(v); else location.hash = v }
  const view: View = (at === 'result' && !result) || (at === 'record' && !record) ? 'home' : at

  function show(pack: Result['pack'], verdict: Verdict, seconds: number, photo = '', crop = '') { setResult({ pack, seconds, photo, crop, verdict }); go('result') }
  function check(pack: Result['pack'], seconds: number, photo = '', crop = '') { if (ledger) show(pack, decide(pack, ledger.rows, undefined, pack.spots), seconds, photo, crop) }
  /** The person says they hold this listed batch: ask for the expiry and the name before saying more. */
  const have = (r: Row) => { const pack = { batches: [r.batch], exp: '', text: '' }; show(pack, decide(pack, [r]), 0) }
  const type = (s: Partial<Start>) => { setFirst({ b: '', e: '', t: '', ...s }); go('type') }
  async function keep(r: Result, aside = false): Promise<Entry> {
    const b = r.verdict.best, at = new Date().toISOString()
    const e: Entry = {
      id: Date.now(), at, name: b?.row.brand || b?.row.product || r.pack.text.slice(0, 40), batch: b?.row.batch || r.pack.batches[0] || '', exp: r.pack.exp, text: r.pack.text,
      photo: r.crop, answer: r.verdict.answer, rowId: b?.row.id ?? '', listMonth: ledger!.month, checkedTo: ledger!.month, ...(aside ? { steps: { aside: at } } : {}),
    }
    await shelf.put(e); await reload()
    return e
  }
  const changed = async (l: Ledger, f: Entry[]) => { setLedger(l); setFound(f); await reload() }
  const late = ledger && Date.now() - new Date(+ledger.month.slice(0, 4), +ledger.month.slice(5), 1).getTime() > 45 * 864e5 // counted from the end of the listed month
  const open = entries.filter(e => e.answer === 'MATCH' && !e.steps?.back).length

  return <div className="app">
    <header className="top"><a href="#home" className="brand"><svg viewBox="0 0 40 24" aria-hidden><rect width="40" height="24" rx="5" /><circle cx="11.5" cy="12" r="6.5" /><circle className="hole" cx="28.5" cy="12" r="6.5" /></svg>DrugSafe-Link</a>
      <button className="lang" onClick={() => setLang(lang === 'en' ? 'ta' : 'en')} lang={lang === 'en' ? 'ta' : 'en'}>{lang === 'en' ? 'தமிழ்' : 'English'}</button></header>
    <nav aria-label={w.menu}>{MENU.map(([v, Icon, k]) => <a key={v} href={`#${v}`} aria-current={view === v ? 'page' : undefined}><Icon aria-hidden /><span>{w[k]}</span>{v === 'recalls' && open > 0 && <i>{open}</i>}</a>)}
      {ledger && <p>{w.month} {month(ledger.month, lang)}<br />{ledger.rows.length.toLocaleString('en-IN')} {w.rows}</p>}</nav>
    <main>
      {error && <p className="notice bad" role="alert">{error === 'BAD_SIGNATURE' ? w.refused : error}</p>}
      {ledger && last > ledger.month && <p className="notice">{fill(w.practice, { m: month(ledger.month, lang) })} <button onClick={() => update().then(u => changed(u.ledger, u.found)).catch(fail)}>{w.takeNew}</button></p>}
      {late && last <= ledger!.month && <p className="notice">{w.old} <button onClick={() => go('take')}>{w.passTake}</button></p>}
      {found.length > 0 && view !== 'recalls' && <p className="notice bad" role="alert">{found.length} {w.foundNow} <button onClick={() => { setFound([]); go('recalls') }}>{w.recalls}</button></p>}
      {audit && audit.fresh.length > 0 && view !== 'shop' && <p className="notice bad" role="alert">{audit.fresh.length} {w.stockFresh} <button onClick={() => go('shop')}>{w.see}</button></p>}
      {ledger && <>
        {view === 'home' && <Home ledger={ledger} w={w} lang={lang} have={have} go={go} type={b => type({ b })} />}
        {view === 'scan' && <Scan w={w} ready check={check} type={type} take={() => go('take')} />}
        {view === 'type' && <Typed w={w} start={first} check={check} close={() => history.back()} />}
        {view === 'result' && result && <VerdictScreen key={`${result.pack.batches.join()}${result.seconds}`} result={result} ledger={ledger} w={w} lang={lang} keep={keep} record={async r => { setRecord(await keep(r, true)); go('record') }} again={() => go('scan')} fix={type} />}
        {view === 'shop' && <div className="shop"><AuditScreen audit={audit} ledger={ledger} bans={bans} entries={entries} w={w} lang={lang} set={async a => { setAudit(a); await stock.keep(a) }} aside={async c => { await stock.setAside(c, ledger, !!audit?.sample); await reload() }} />
          <Shelf entries={entries} w={w} lang={lang} open={() => go('recalls')} drop={async id => { await shelf.drop(id); await reload() }} scan={() => go('scan')} /></div>}
        {view === 'recalls' && <Recalls entries={entries} w={w} lang={lang} open={e => { setRecord(e); go('record') }} changed={reload} scan={() => go('scan')} />}
        {view === 'record' && record && <Record entry={record} row={ledger.rows.find(r => r.id === record.rowId)} w={w} lang={lang} done={async () => { await reload(); go('recalls') }} />}
        {view === 'give' && <Give ledger={ledger} w={w} lang={lang} />}
        {view === 'take' && <Take ledger={ledger} w={w} lang={lang} changed={changed} />}
        {view === 'speed' && <Speed ledger={ledger} />}
        {view === 'radar' && <Radar w={w} lang={lang} />}
        {view === 'works' && <Works ledger={ledger} w={w} lang={lang} changed={changed} />}
      </>}
    </main>
  </div>
}
