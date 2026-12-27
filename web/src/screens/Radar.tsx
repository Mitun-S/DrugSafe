import { useEffect, useState } from 'react'
import { fill, month, type Lang, type Words } from '../i18n.ts'
import { Columns, Figure, PocketRows } from '../ui.tsx'

type Count = [string, number]
type Bins = { edges: number[]; counts: number[]; median: number; n: number }
type Data = {
  newest: string; oldest: string; entries: number; months: Count[]; reasons: { all: Count[] }; states: Count[]; lag: Bins; left: Bins
  repeat: { two_plus: number; all: number; top: { name: string; state: string; batches: number; months: number; why: Count[] }[] }
  missing: { months: string[]; states: [string, number[]][] }
}
/** India as a grid of pockets: short name, column, row. No borders are drawn. */
const PLACE: Record<string, [string, number, number]> = {
  'Jammu and Kashmir': ['JK', 3, 1], Ladakh: ['LA', 4, 1], Punjab: ['PB', 2, 2], Chandigarh: ['CH', 3, 2], 'Himachal Pradesh': ['HP', 4, 2], Uttarakhand: ['UK', 5, 2],
  Rajasthan: ['RJ', 2, 3], Haryana: ['HR', 3, 3], Delhi: ['DL', 4, 3], 'Uttar Pradesh': ['UP', 5, 3], Bihar: ['BR', 6, 3], Sikkim: ['SK', 7, 3], Assam: ['AS', 8, 3], 'Arunachal Pradesh': ['AR', 9, 3],
  Gujarat: ['GJ', 2, 4], 'Madhya Pradesh': ['MP', 3, 4], Chhattisgarh: ['CG', 4, 4], Jharkhand: ['JH', 5, 4], 'West Bengal': ['WB', 6, 4], Meghalaya: ['ML', 8, 4], Nagaland: ['NL', 9, 4],
  'Daman, Diu and Dadra': ['DD', 1, 5], Maharashtra: ['MH', 2, 5], Telangana: ['TS', 3, 5], Odisha: ['OD', 4, 5], Tripura: ['TR', 7, 5], Mizoram: ['MZ', 8, 5], Manipur: ['MN', 9, 5],
  Goa: ['GA', 2, 6], Karnataka: ['KA', 3, 6], 'Andhra Pradesh': ['AP', 4, 6], Lakshadweep: ['LD', 1, 7], Kerala: ['KL', 3, 7], 'Tamil Nadu': ['TN', 4, 7], Puducherry: ['PY', 5, 7], 'Andaman and Nicobar': ['AN', 8, 7],
}
const STEPS = [1, 25, 100, 250, 700] // where each darker shade starts
const clean = (s: string) => s.replace(/ And /g, ' and ').replace('Chhattishgarh', 'Chhattisgarh').replace('Orissa', 'Odisha')

function StateMap({ states, w }: { states: Count[]; w: Words }) {
  const [at, setAt] = useState(states[0][0]), n = new Map(states)
  const other = states.filter(([s]) => !PLACE[s])
  return <div className="mapbox">
    <div className="map">{Object.entries(PLACE).map(([name, [short, x, y]]) => { const v = n.get(name) ?? 0
      return <button key={name} className={`s${STEPS.filter(e => v >= e).length}`} style={{ gridColumn: x, gridRow: y }} aria-label={`${short} ${v || ''} ${name}: ${v}`} aria-pressed={at === name} onClick={() => setAt(name)} onPointerEnter={() => setAt(name)}><b>{short}</b>{v > 0 && <small>{v}</small>}</button> })}</div>
    <p className="reading" role="status"><b>{at}</b> {(n.get(at) ?? 0).toLocaleString('en-IN')} {w.batches}</p>
    <p className="key" aria-hidden>{STEPS.map((e, i) => <span key={e}><i className={`s${i + 1}`} />{STEPS[i + 1] ? `${e} to ${STEPS[i + 1] - 1}` : `${e}+`}</span>)}</p>
    <p className="quiet">{other.map(([s, v]) => `${s === 'Not known' ? w.unknown : w.abroad}: ${v}`).join('. ')}</p>
  </div>
}
export function Radar({ w, lang }: { w: Words; lang: Lang }) {
  const [d, setD] = useState<Data | null>(null), [all, setAll] = useState(false), [every, setEvery] = useState(false)
  useEffect(() => { void fetch(new URL('data/radar.json', document.baseURI)).then(r => r.json()).then(setD) }, [])
  if (!d) return null
  const mean = (l: Count[]) => Math.round(l.reduce((n, [, v]) => n + v, 0) / l.length)
  const bins = (b: Bins, first: string) => b.counts.map((value, i) => ({ name: i === 0 ? first : i === b.edges.length ? `${b.edges[i - 1]} ${w.orMore}` : `${b.edges[i - 1]} to ${b.edges[i] - 1}`, value }))
  const lag = bins(d.lag, `0 to ${d.lag.edges[0] - 1}`), left = bins(d.left, w.expiredBin), first = d.months.filter(([m]) => m.startsWith(d.oldest.slice(0, 4)))
  const why = d.reasons.all.map(([g, value]) => ({ name: w.reasons[g], value })), makers = d.repeat.top.slice(0, all ? 40 : 8), quiet = d.missing.states.slice(0, every ? 99 : 12)
  return <div className="radar">
    <h1>{w.radar}</h1>
    <Figure wide w={w} title={fill(w.r1, { n: d.entries, a: month(d.oldest, lang), b: month(d.newest, lang) })} says={fill(w.r1s, { x: mean(first), a: d.oldest.slice(0, 4), y: mean(d.months.slice(-12)) })} head={[w.monthCol, w.count]} rows={d.months.map(([m, v]) => [month(m, lang), v])}>
      <Columns label={w.radar} unit={w.batches} bars={d.months.map(([m, value]) => ({ name: month(m, lang), value, tick: m.endsWith('-01') ? m.slice(0, 4) : '' }))} /></Figure>
    <Figure w={w} title={w.r3} says={w.r3s} head={[w.state, w.count]} rows={d.states}><StateMap states={d.states} w={w} /></Figure>
    <Figure w={w} title={w.r2} says={fill(w.r2s, { n: 100 })} head={[w.why, w.count]} rows={why.map(x => [x.name, x.value])}><PocketRows rows={why} unit={100} /></Figure>
    <Figure w={w} title={w.r4} says={fill(w.r4s, { n: d.lag.median })} head={[w.months, w.count]} rows={lag.map(b => [b.name, b.value])}><Columns label={w.r4} unit={w.batches} bars={lag} /><p className="axis">{w.months}</p></Figure>
    <Figure w={w} title={w.r5} says={fill(w.r5s, { n: d.left.median })} head={[w.months, w.count]} rows={left.map(b => [b.name, b.value])}><Columns label={w.r5} unit={w.batches} bars={left} /><p className="axis">{w.months}</p></Figure>
    <Figure wide w={w} title={w.r6} says={w.r6s} head={[w.state, ...d.missing.months.map(m => month(m, lang))]} rows={d.missing.states.map(([s, v]) => [clean(s), ...v.map(x => (x ? '0' : '1'))])}>
      <div className="grid12"><p aria-hidden><span /><span className="run">{d.missing.months.map(m => <small key={m}>{month(m, lang).split(' ')[0]}</small>)}</span></p>
        {quiet.map(([s, v]) => <p key={s} role="img" aria-label={`${clean(s)}: ${v.filter(x => !x).length} / ${v.length}`}><span>{clean(s)}</span><span className="run" aria-hidden>{v.map((x, i) => <i key={i} className={x ? 'hollow' : ''} />)}</span></p>)}</div>
      <button className="plain" onClick={() => setEvery(!every)}>{every ? w.showLess : w.showAll}</button></Figure>
    <section className="figure wide"><h2>{w.r7}</h2><p>{fill(w.r7s, { a: d.repeat.two_plus, b: d.repeat.all })}</p>
      <div className="tablebox" tabIndex={0}><table><thead><tr><th scope="col">{w.maker}</th><th scope="col">{w.state}</th><th scope="col">{w.count}</th><th scope="col">{w.why}</th></tr></thead>
        <tbody>{makers.map(m => <tr key={m.name}><th scope="row">{m.name}</th><td>{m.state || w.unknown}</td><td>{m.batches}</td><td>{m.why.map(([g, n]) => `${w.reasons[g]} (${n})`).join(', ')}</td></tr>)}</tbody></table></div>
      <button className="plain" onClick={() => setAll(!all)}>{all ? w.showLess : w.showAll}</button></section>
  </div>
}
