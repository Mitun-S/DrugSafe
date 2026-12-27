import { Camera, Keyboard, Search, X } from 'lucide-react'
import { useDeferredValue, useMemo, useState } from 'react'
import type { Ledger } from '../core/pack.ts'
import type { Row } from '../core/score.ts'
import { search } from '../core/search.ts'
import { fill, month, type Lang, type Words } from '../i18n.ts'
import { Code, PocketRows } from '../ui.tsx'

const FIRST = 8
export function Home({ ledger, w, lang, have, go, type }: { ledger: Ledger; w: Words; lang: Lang; have: (r: Row) => void; go: (v: 'scan' | 'radar') => void; type: (batch: string) => void }) {
  const [q, setQ] = useState(''), [at, setAt] = useState<Row | null>(null)
  const asked = useDeferredValue(q)
  const m = month(ledger.month, lang)
  const { now, live, why } = useMemo(() => {
    const now = ledger.rows.filter(r => r.months.includes(ledger.month)), count = new Map<string, number>()
    for (const r of now) count.set(r.group, (count.get(r.group) ?? 0) + 1)
    return { now, live: ledger.rows.filter(r => r.exp > ledger.month).length, why: [...count].sort((a, b) => b[1] - a[1]).slice(0, 4) }
  }, [ledger])
  const hits = useMemo(() => search(ledger.rows, asked), [ledger, asked]), ids = useMemo(() => new Set(hits.map(r => r.id)), [hits])
  const looking = asked.replace(/[^A-Za-z0-9]/g, '').length > 1
  const touch = (e: React.PointerEvent | React.MouseEvent) => { const i = (e.target as HTMLElement).dataset.i; if (i) setAt(now[+i]) }
  return <div className="home">
    <section className="ask0">
      <h1>{w.ask0}</h1>
      <div className="search">
        <Search aria-hidden /><input type="search" value={q} onChange={e => setQ(e.target.value)} placeholder={w.searchHint} aria-label={w.searchHint} autoComplete="off" autoCapitalize="characters" spellCheck={false} enterKeyHint="search" />
        {q && <button className="icon" aria-label={w.clear} onClick={() => setQ('')}><X aria-hidden /></button>}
      </div>
      {!looking && <div className="row"><button className="main" onClick={() => go('scan')}><Camera aria-hidden />{w.scanPack}</button><button onClick={() => type('')}><Keyboard aria-hidden />{w.typePack}</button></div>}
      {!looking && <div className="facts"><p className="try">{w.tryOne} <button className="plain" onClick={() => setQ('SR-13')}>SR-13, Coldrif</button></p>
        <p>{fill(w.stillIn, { n: live })}</p>{ledger.missing.length > 0 && <p>{fill(w.silent, { n: ledger.missing.length, m })}</p>}</div>}
      {looking && <div className="hits">
        <p role="status">{hits.length === 0 ? w.noHits : hits.length === 1 ? w.hit1 : fill(w.hits, { n: hits.length })}</p>
        <ul>{hits.slice(0, FIRST).map(r => <li key={r.id}>
          <button onClick={() => have(r)} aria-label={`${r.batch}, ${r.brand || r.product}. ${w.havePack}`}><Code text={r.batch} /><span><b>{r.brand || r.product}</b>{r.maker}</span><small>{w.expiry} {month(r.exp, lang) || '?'}<br />{w.reasons[r.group]}</small></button>
        </li>)}</ul>
        {hits.length > FIRST && <p className="quiet">{fill(w.more, { n: FIRST })}</p>}
        <button onClick={() => type(/\d/.test(q) ? q.trim().toUpperCase() : '')}>{w.withExp}</button>
      </div>}
    </section>
    <section className="sheetbox">
      <p>{fill(w.sheet, { n: now.length, m })}</p>
      <div className="foil" role="img" aria-label={fill(w.sheet, { n: now.length, m })} onPointerOver={touch} onClick={touch}>
        {now.map((r, i) => <i key={r.id} data-i={i} className={looking && ids.has(r.id) ? 'pop' : at?.id === r.id ? 'at' : ''} />)}
      </div>
      <div className="under">{at ? <><Code text={at.batch} /><p><b>{at.brand || at.product}</b><br />{at.maker}<br />{w.reasons[at.group]}</p><button onClick={() => have(at)}>{w.havePack}</button></> : <p className="quiet">{w.sheetHint}</p>}</div>
    </section>
    <section className="month">
      <h2>{fill(w.thisMonth, { m })}</h2>
      <PocketRows rows={why.map(([g, n]) => ({ name: w.reasons[g], value: n }))} unit={5} />
      <button onClick={() => go('radar')}>{w.seeRadar}</button>
    </section>
  </div>
}
