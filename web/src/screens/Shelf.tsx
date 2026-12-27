import { Download, Trash2 } from 'lucide-react'
import { month, type Lang, type Words } from '../i18n.ts'
import type { Entry } from '../store.ts'
import { Code, Pocket } from '../ui.tsx'

export function csv(entries: Entry[]) {
  const cols = ['scanned', 'medicine', 'batch', 'expiry', 'verdict', 'list_month', 'found_by_update', 'held', 'sold', 'bought_from', 'set_aside', 'told', 'returned', 'note']
  const q = (s = '') => `"${(/^[=+\-@\t\r]/.test(s) ? "'" + s : s).replaceAll('"', '""')}"` // a leading = would run as a formula in Excel
  return '\uFEFF' + [cols.join(','), ...entries.map(e => [e.at, e.name, e.batch, e.exp, e.answer, e.checkedTo, e.foundLater, e.record?.held, e.record?.sold, e.record?.from, e.record?.setAside ?? e.steps?.aside, e.record?.told ?? e.steps?.told, e.record?.returned ?? e.steps?.back, e.record?.note].map(q).join(','))].join('\r\n')
}
export function Shelf({ entries, w, lang, open, drop, scan }: { entries: Entry[]; w: Words; lang: Lang; open: () => void; drop: (id: number) => void; scan: () => void }) {
  const save = () => { const a = document.createElement('a'); a.href = URL.createObjectURL(new Blob([csv(entries)], { type: 'text/csv' })); a.download = 'drugsafe-records.csv'; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 5000) }
  return <div className="shelf">
    <div className="line"><h1>{w.packs}</h1>{entries.length > 0 && <button onClick={save}><Download aria-hidden />{w.csv}</button>}</div>
    {!entries.length && <section className="empty"><Pocket state="empty" /><p>{w.shelfEmpty}</p><button className="main" onClick={scan}>{w.scanPack}</button></section>}
    <ul className="packs">{entries.map(e => <li key={e.id} className={e.answer}>
      <Pocket state={e.answer === 'MATCH' ? 'popped' : e.answer === 'NEAR' ? 'dented' : 'sealed'} />
      <div><strong>{w[e.answer]}</strong><Code text={e.batch} /><span>{e.name}</span><small>{w.expiry} {month(e.exp, lang) || '?'}. {w.checked} {month(e.checkedTo, lang)}.</small>{e.foundLater && <small className="later">{w.foundLater} {month(e.foundLater, lang)}</small>}</div>
      <div className="row">{e.rowId && e.answer === 'MATCH' && <button onClick={open}>{w.recalls}</button>}<button className="icon" aria-label={`${w.remove} ${e.batch}`} onClick={() => drop(e.id)}><Trash2 aria-hidden /></button></div>
    </li>)}</ul>
  </div>
}
