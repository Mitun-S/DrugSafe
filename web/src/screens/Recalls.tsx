import { useEffect, useState } from 'react'
import { fill, month, type Lang, type Words } from '../i18n.ts'
import { shelf, type Entry } from '../store.ts'
import { Sharing } from './Sharing.tsx'
import { Code, Pocket } from '../ui.tsx'

/** The strictest class in the CDSCO recall guideline: 24 hours to stop the sale, 72 to recall. */
export const STOP = 24, BACK = 72
const hours = (iso: string, now: number) => (now - new Date(iso).getTime()) / 36e5
export const clock = (e: Entry, now: number) => {
  const h = hours(e.foundAt ?? e.at, now), done = !!e.steps?.back
  return { h, done, left: e.steps?.aside ? BACK - h : STOP - h, stage: done ? 'done' as const : e.steps?.aside ? 'back' as const : 'stop' as const }
}
export function Recalls({ entries, w, lang, open, changed, scan }: { entries: Entry[]; w: Words; lang: Lang; open: (e: Entry) => void; changed: () => void; scan: () => void }) {
  const [now, setNow] = useState(Date.now)
  useEffect(() => { const id = setInterval(() => setNow(Date.now()), 30_000); return () => clearInterval(id) }, [])
  const cases = entries.filter(e => e.answer === 'MATCH' && e.rowId).sort((a, b) => +!!a.steps?.back - +!!b.steps?.back)
  const set = async (e: Entry, k: 'aside' | 'told' | 'back', on: boolean) => { await shelf.put({ ...e, steps: { ...e.steps, [k]: on ? new Date().toISOString() : undefined } }); setNow(Date.now()); changed() }
  return <div className="recalls"><h1>{w.recallHead}</h1><p className="intro">{w.recallNote}</p>
    {!cases.length && <section className="empty"><Pocket state="empty" /><p>{w.noMatchYet}</p><button className="main" onClick={scan}>{w.scanPack}</button></section>}
    {cases.map(e => { const c = clock(e, now), n = Math.max(0, Math.floor(c.left)), late = !c.done && c.left < 0
      return <article key={e.id} className={late ? 'case late' : 'case'}>
        <header><div><Code big text={e.batch} /><p><b>{e.name}</b>, {w.expiry} {month(e.exp, lang) || '?'}</p></div>
          <p className="clock" role="status">{c.done ? w.doneCase : late ? (c.stage === 'stop' ? w.lateStop : w.lateBack) : fill(c.stage === 'stop' ? w.stopIn : w.backIn, { h: n })}<small>{c.h < 1 ? w.justNow : fill(w.timeAgo, { h: Math.floor(c.h) })}</small></p></header>
        <ol>{([['found', w.stFound, e.foundAt ?? e.at], ['aside', w.stAside, e.steps?.aside], ['told', w.stTold, e.steps?.told], ['back', w.stBack, e.steps?.back]] as const).map(([k, name, at]) =>
          <li key={k} className={at ? 'done' : ''}><i aria-hidden /><b>{name}</b>{at ? <small>{new Date(at).toLocaleString(lang === 'ta' ? 'ta-IN' : 'en-IN', { day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' })}</small> : null}
            {k !== 'found' && <button className="plain" onClick={() => set(e, k, !at)} aria-label={`${at ? w.undo : w.mark}: ${name}`}>{at ? w.undo : w.mark}</button>}</li>)}</ol>
        <button onClick={() => open(e)}>{w.openRecord}</button>
      </article> })}
    <Sharing entries={entries} w={w} lang={lang} />
  </div>
}
