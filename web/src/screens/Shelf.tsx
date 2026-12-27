import { month, type Lang, type Words } from '../i18n.ts'
import type { Entry } from '../store.ts'
import { Code } from './Verdict.tsx'

export function csv(entries: Entry[]) {
  const cols = ['scanned', 'medicine', 'batch', 'expiry', 'verdict', 'list_month', 'found_by_update', 'held', 'sold', 'bought_from', 'set_aside', 'told', 'returned', 'note']
  const q = (s = '') => `"${(/^[=+\-@]/.test(s) ? "'" + s : s).replaceAll('"', '""')}"` // a leading = would run as a formula in Excel
  return '\uFEFF' + [cols.join(','), ...entries.map(e => [e.at, e.name, e.batch, e.exp, e.answer, e.checkedTo, e.foundLater, e.record?.held, e.record?.sold, e.record?.from, e.record?.setAside, e.record?.told, e.record?.returned, e.record?.note].map(q).join(','))].join('\r\n')
}
export function Shelf({ entries, w, lang, open, drop }: { entries: Entry[]; w: Words; lang: Lang; open: (e: Entry) => void; drop: (id: number) => void }) {
  if (!entries.length) return <p className="empty">{w.shelfEmpty}</p>
  const save = () => { const a = document.createElement('a'); a.href = URL.createObjectURL(new Blob([csv(entries)], { type: 'text/csv' })); a.download = 'drugsafe-records.csv'; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 5000) }
  return <section className="shelf">
    {entries.map(e => <article key={e.id} className={`card ${e.answer}`}>
      <div className="line"><span className="tag">{w[e.answer]}</span><small>{w.checked} {month(e.checkedTo, lang)}</small></div>
      <h2>{e.name}</h2><Code text={e.batch} /> <span>{month(e.exp, lang)}</span>
      {e.foundLater && <p className="later">{w.foundLater} {month(e.foundLater, lang)}</p>}
      <div className="row">{e.rowId && e.answer === 'MATCH' && <button className="main" onClick={() => open(e)}>{w.recordTitle}</button>}<button onClick={() => drop(e.id)}>{w.remove}</button></div>
    </article>)}
    <button onClick={save}>{w.csv}</button>
  </section>
}
