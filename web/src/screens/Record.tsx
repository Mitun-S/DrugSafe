import { useEffect, useState } from 'react'
import type { Row } from '../core/score.ts'
import { month, type Lang, type Words } from '../i18n.ts'
import { canShare, printPage, shareText } from '../phone.ts'
import { kv, shelf, type Entry } from '../store.ts'

const day = (iso = '') => (iso ? new Date(iso).toLocaleDateString('en-CA') : '')
export function Record({ entry, row, w, lang, done }: { entry: Entry; row?: Row; w: Words; lang: Lang; done: () => void }) {
  const [r, setR] = useState(entry.record ?? { held: '', sold: '', from: '', setAside: day(entry.steps?.aside), told: day(entry.steps?.told), returned: day(entry.steps?.back), note: '' })
  const [shop, setShop] = useState('')
  useEffect(() => { void kv.get<string>('shop').then(s => s && setShop(s)) }, [])
  const save = async () => { await kv.set('shop', shop); const iso = (d: string, old?: string) => (!d ? undefined : old && day(old) === d ? old : new Date(`${d}T12:00`).toISOString())
    await shelf.put({ ...entry, record: r, steps: { aside: iso(r.setAside, entry.steps?.aside), told: iso(r.told, entry.steps?.told), back: iso(r.returned, entry.steps?.back) } }) }
  const field = (k: keyof typeof r, type = 'text') => <label>{w[k]}<input type={type} value={r[k]} min={type === 'number' ? 0 : undefined} onChange={e => setR({ ...r, [k]: e.target.value })} /></label>
  const text = `${w.recordTitle}\n${row?.product}\n${w.batch}: ${row?.batch}\n${w.expiry}: ${month(row?.exp ?? '', lang)}\n${w.maker}: ${row?.maker}\n${w.official}: ${row?.reason}\n${w.listed}: CDSCO ${row?.months.map(m => month(m, lang)).join(', ')}\n${w.held}: ${r.held}\n${w.setAside}: ${r.setAside}\n${shop}`
  return <section className="form sheet">
    <h1>{w.recordTitle}</h1><p className="quiet">{w.recordNote}</p>
    {row && <dl>{[[w.product, row.product], [w.batch, row.batch], [w.expiry, month(row.exp, lang)], [w.maker, row.maker], [w.official, row.reason], [w.listed, `CDSCO, ${row.months.map(m => month(m, lang)).join(', ')}`], [w.by, row.lab]].map(([k, x]) => <div key={k}><dt>{k}</dt><dd>{x}</dd></div>)}</dl>}
    <label>{w.shop}<input value={shop} onChange={e => setShop(e.target.value)} /></label>
    {field('held', 'number')}{field('sold', 'number')}{field('from')}{field('setAside', 'date')}{field('told', 'date')}{field('returned', 'date')}{field('note')}
    <p className="signline">{w.sign}</p>
    <div className="stack noprint">
      <button className="main" onClick={async () => { await save(); done() }}>{w.save}</button>
      <button onClick={async () => { await save(); printPage() }}>{w.print}</button>
      {canShare && <button onClick={async () => { await save(); void shareText(w.recordTitle, text) }}>{w.share}</button>}
    </div>
  </section>
}
