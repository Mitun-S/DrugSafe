import { useState, type ReactNode } from 'react'
import type { Words } from './i18n.ts'

/** A batch code set like the dot-matrix print on a pack, with the doubtful places marked. */
export const Code = ({ text, mark = [], big = false }: { text: string; mark?: number[]; big?: boolean }) =>
  <span className={big ? 'tiles big' : 'tiles'} role="img" aria-label={[...text].join(' ')}>{[...text].map((c, i) => <b key={i} className={mark.includes(i) ? 'mark' : ''}>{c}</b>)}</span>

/** One pill pocket: sealed, dented or popped. */
export const Pocket = ({ state }: { state: 'sealed' | 'dented' | 'popped' | 'empty' }) =>
  <svg className={`pocket ${state}`} viewBox="0 0 100 100" aria-hidden>
    <rect className="foil" x="2" y="2" width="96" height="96" rx="14" />
    {state === 'popped' ? <><path className="tear" d="M50 13 61 20 74 17 78 31 90 38 84 50 89 63 77 69 73 83 60 80 50 88 39 80 26 83 23 69 11 62 17 50 10 37 23 31 27 17 39 21Z" /><path className="flap" d="M27 17 39 21 50 13 45 33 33 35Z" /></>
      : <><circle className="dome" cx="50" cy="50" r="35" />{state === 'dented' ? <path className="mark" d="M39 41c0-15 23-15 23 0 0 9-12 9-12 19M50 71v1" /> : <path className="shine" d="M27 45a24 24 0 0 1 18-18" />}</>}
  </svg>

/** A chart with one plain sentence and a table of the same numbers. */
export function Figure({ title, says, head, rows, w, children, wide }: { title: string; says: string; head: string[]; rows: (string | number)[][]; w: Words; children: ReactNode; wide?: boolean }) {
  const [table, setTable] = useState(false)
  return <figure className={wide ? 'figure wide' : 'figure'}>
    <figcaption><h2>{title}</h2><p>{says}</p></figcaption>
    {table ? <div className="tablebox" tabIndex={0}><table><thead><tr>{head.map(h => <th key={h} scope="col">{h}</th>)}</tr></thead><tbody>{rows.map((r, i) => <tr key={i}>{r.map((c, j) => j ? <td key={j}>{typeof c === 'number' ? c.toLocaleString('en-IN') : c}</td> : <th key={j} scope="row">{c}</th>)}</tr>)}</tbody></table></div> : children}
    <button className="plain" onClick={() => setTable(!table)}>{table ? w.asChart : w.asTable}</button>
  </figure>
}

export type Bar = { name: string; value: number; tick?: string }
/** Upright bars with the value of the one you point at. */
export function Columns({ bars, unit, label }: { bars: Bar[]; unit: string; label: string }) {
  const [at, setAt] = useState(-1), top = Math.max(...bars.map(b => b.value)), many = bars.length > 20
  const show = at >= 0 ? at : bars.reduce((m, b, i) => (b.value > bars[m].value ? i : m), 0), b = bars[show]
  const find = (e: React.PointerEvent<HTMLDivElement>) => { const r = e.currentTarget.getBoundingClientRect(); setAt(Math.min(bars.length - 1, Math.max(0, Math.floor(((e.clientX - r.left) / r.width) * bars.length)))) }
  return <div className="columns" role="img" aria-label={`${label}. ${b.name}: ${b.value} ${unit}`}>
    <div className="plot" style={{ gap: many ? 1 : 6 }} onPointerMove={find} onPointerDown={find} onPointerLeave={() => setAt(-1)}>
      {bars.map((c, i) => <i key={i} className={i === show ? 'at' : ''} style={{ height: `${Math.max(1, (c.value / top) * 100)}%` }} />)}
      <span className="tip" style={{ left: `clamp(64px, ${((show + 0.5) / bars.length) * 100}%, calc(100% - 64px))`, bottom: `calc(${(b.value / top) * 100}% + 6px)` }}><b>{b.value.toLocaleString('en-IN')}</b> {many ? b.name : ''}</span>
    </div>
    <div className="ticks" style={{ gap: many ? 1 : 6 }}>{bars.map((c, i) => <span key={i}>{many ? c.tick : c.name}</span>)}</div>
  </div>
}

/** Rows of pill pockets: each one stands for `unit` batches, a small one for less than half of that. */
export const PocketRows = ({ rows, unit }: { rows: Bar[]; unit: number }) =>
  <ul className="pocketrows">{rows.map(r => <li key={r.name}><span>{r.name}</span><span className="run" aria-hidden>{Array.from({ length: Math.max(1, Math.round(r.value / unit)) }, (_, i) => <i key={i} className={r.value < unit / 2 ? 'part' : ''} />)}</span><b>{r.value.toLocaleString('en-IN')}</b></li>)}</ul>
