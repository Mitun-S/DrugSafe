import { printPage } from '../phone.ts'
import { FileSpreadsheet, Printer, Store } from 'lucide-react'
import { useEffect, useMemo, useRef, useState } from 'react'
import { check, isAside, type Audit } from '../audit.ts'
import type { Ban } from '../core/bans.ts'
import { checkNote, writeNote } from '../core/notes.ts'
import type { Ledger } from '../core/pack.ts'
import { asPack, type Checked, type Columns, type Field, type Sheet } from '../core/stock.ts'
import { fill, month, type Lang, type Words } from '../i18n.ts'
import type { Entry } from '../store.ts'
import { Code } from '../ui.tsx'
import { Ask, Evidence, settle } from './Verdict.tsx'

const FIELDS: [Field, keyof Words][] = [['batch', 'cBatch'], ['exp', 'cExp'], ['name', 'cName'], ['maker', 'cMaker'], ['qty', 'cQty'], ['price', 'cPrice'], ['from', 'cFrom']]
const rupees = (n: number) => `₹${Math.round(n).toLocaleString('en-IN')}`
const worth = (list: Checked[]) => list.reduce((n, c) => n + c.line.qty * c.line.price, 0)

type Props = { audit: Audit | null; ledger: Ledger; bans: Ban[]; entries: Entry[]; w: Words; lang: Lang; set: (a: Audit | null) => Promise<void>; aside: (c: Checked[]) => Promise<void> }
export function AuditScreen({ audit, ledger, bans, entries, w, lang, set, aside }: Props) {
  const file = useRef<HTMLInputElement>(null), [part, setPart] = useState(-1), [error, setError] = useState(''), [note, setNote] = useState<string | null>(null)
  const [sheet, setSheet] = useState<{ s: Sheet; file: string; sample: boolean } | null>(null) // kept only while the page is open, to change columns
  async function run(name: string, sample: boolean, job: { raw?: Uint8Array; sheet?: Sheet; cols?: Columns }) {
    setPart(0); setError('')
    if (job.raw) { setSheet(null); await set(null) }
    try {
      const f = await check(job, ledger, bans, { sheet: s => setSheet({ s, file: name, sample }), part: setPart })
      await set({ ...f, file: name, sample, month: ledger.month, said: {}, fresh: [] })
    } catch (e) { setError((e as Error).message) }
    setPart(-1)
  }
  const pick = async (f?: File) => { if (!f) return; if (f.size > 5e6) return setError('TOO_BIG'); await run(f.name, false, { raw: new Uint8Array(await f.arrayBuffer()) }) }
  const sample = async () => run('shop.csv', true, { raw: new Uint8Array(await (await fetch(new URL('demo/shop.csv', document.baseURI).href)).arrayBuffer()) })
  const match = useMemo(() => audit?.flagged.filter(c => c.answer === 'MATCH') ?? [], [audit]), near = useMemo(() => audit?.flagged.filter(c => c.answer === 'NEAR') ?? [], [audit])
  const blank = audit?.flagged.filter(c => c.answer === 'UNREAD').length ?? 0, waiting = match.filter(c => !isAside(c, entries)), put = match.filter(c => isAside(c, entries))
  const suppliers = [...new Set(put.map(c => c.line.from))].sort()
  async function said(c: Checked, same: boolean, now: Checked) {
    if (!audit) return
    const flagged = audit.flagged.flatMap(x => (x.line.n !== c.line.n ? [x] : now.answer === 'NOT_LISTED' ? [] : [now]))
    await set({ ...audit, flagged, said: { ...audit.said, [c.line.n]: { row: c.best!.row.id, same } } })
  }
  if (note !== null && audit) return <NoteSheet supplier={note} items={put.filter(c => c.line.from === note)} ledger={ledger} w={w} lang={lang} close={() => setNote(null)} />

  return <section className="audit">
    <h1>{w.stockTitle}</h1>
    <input ref={file} type="file" accept=".csv,.txt,.tsv,.xlsx,text/csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" hidden onChange={e => { void pick(e.target.files?.[0]); e.target.value = '' }} />
    {error && <p className="notice bad" role="alert">{w.errors[error] ?? w.errors.BAD_FILE}</p>}
    {part >= 0 && <div className="wait" role="status"><p className="lead">{w.stockBusy}</p><progress value={part || undefined} /></div>}
    {part < 0 && !audit && <div className="drop" onDragOver={e => e.preventDefault()} onDrop={e => { e.preventDefault(); void pick(e.dataTransfer.files[0]) }}>
      <p className="lead">{fill(w.stockLead, { n: ledger.rows.length })}</p>
      <div className="row"><button className="main" onClick={() => file.current!.click()}><FileSpreadsheet aria-hidden />{w.stockPick}</button><button onClick={sample}><Store aria-hidden />{w.stockTry}</button></div>
      <p className="quiet">{w.stockKinds}</p>
    </div>}
    {part < 0 && audit && <>
      <div className="sum">
        <div className="says"><p className="count" role="status">{fill(match.length ? w.stockSays : w.stockNone, { n: match.length, t: audit.lines.length })}</p>
          <p>{match.length || near.length ? fill(w.stockMore, { n: near.length, o: audit.lines.length - match.length - near.length - blank }) : w.stockNoneNote}</p>
          {match.length > 0 && worth(match) > 0 && <p>{w.stockValue}: <b>{rupees(worth(match))}</b></p>}
          <p className="quiet">{audit.sample ? w.stockSample : audit.file} {fill(w.stockTook, { s: Math.max(0.1, audit.seconds).toFixed(1), m: month(audit.month, lang) })} {w.stockAgain}</p>
          <div className="row">{waiting.length > 1 && <button className="main" onClick={() => aside(waiting)}>{fill(w.asideAll, { n: waiting.length })}</button>}<button onClick={() => { setSheet(null); void set(null) }}>{w.stockOther}</button></div></div>
        <Sheet1 audit={audit} match={match} near={near} w={w} />
      </div>
      {match.length > 0 && <section><h2>{w.asideTitle}</h2><ul className="found">{match.map(c => <li key={c.line.n} className={audit.fresh.includes(c.line.n) ? 'fresh' : ''}>
        <Code text={c.best!.row.batch} /><div><strong>{c.best!.row.brand || c.best!.row.product}</strong><small>{w.reasons[c.best!.row.group]}. {w.listed}: {month(c.best!.row.months.at(-1)!, lang)}</small></div>
        <small>{fill(w.shelfLine, { n: c.line.n })}{c.line.qty > 0 && `, ${fill(w.packsQty, { n: c.line.qty })}`}<br />{c.line.from}</small>
        {isAside(c, entries) ? <b className="put">{w.asideDone}</b> : <button onClick={() => aside([c])}>{w.asideOne}</button>}</li>)}</ul></section>}
      {near.length > 0 && <Look key={near.length} list={near} ledger={ledger} w={w} lang={lang} said={said} />}
      {audit.bans.length > 0 && <section><h2>{w.banTitle}</h2><p className="quiet">{w.banNote}</p><ul className="found bans">{audit.bans.slice(0, 200).map(({ n, id }) => { const b = bans.find(x => x.id === id), l = audit.lines.find(x => x.n === n)
        return b && l && <li key={n}><Code text={l.batch || '?'} /><div><strong>{l.name}</strong><small lang="en">{b.text}</small></div><small>{fill(w.shelfLine, { n })}<br />{fill(w.banLine, { s: b.notice, d: b.date.split('-').reverse().join('.') })}</small><b>{w[b.kind]}</b></li> })}</ul></section>}
      {suppliers.length > 0 && <section><h2>{w.notesTitle}</h2><p className="quiet">{w.notesHelp}</p><ul className="found notes">{suppliers.map(s => { const mine = put.filter(c => c.line.from === s); return <li key={s}><strong>{s || w.noSupplier}</strong><small>{mine.length} {w.batches}{worth(mine) > 0 && `, ${rupees(worth(mine))}`}</small><button onClick={() => { setNote(s); scrollTo(0, 0) }}>{w.noteMake}</button></li> })}</ul></section>}
      {(blank > 0 || audit.noDate > 0) && <p className="quiet">{blank > 0 && fill(w.noBatchLines, { n: blank })} {audit.noDate > 0 && fill(w.noDateLines, { n: audit.noDate })}</p>}
    </>}
    {part < 0 && sheet && <ColumnPicker key={sheet.file} sheet={sheet.s} open={error === 'NO_BATCH'} w={w} run={cols => run(sheet.file, sheet.sample, { sheet: sheet.s, cols })} />}
  </section>
}

/** The whole stock as a sheet of pockets. Listed lines are popped, doubtful ones amber. */
function Sheet1({ audit, match, near, w }: { audit: Audit; match: Checked[]; near: Checked[]; w: Words }) {
  const each = Math.max(1, Math.ceil(audit.lines.length / 1500)), size = Math.ceil(audit.lines.length / each)
  const at = useMemo(() => { const place = new Map(audit.lines.map((l, i) => [l.n, Math.floor(i / each)])), m = new Map<number, string>(); for (const c of near) m.set(place.get(c.line.n)!, 'near'); for (const c of match) m.set(place.get(c.line.n)!, 'pop'); return m }, [audit, match, near, each])
  return <div className="sheetbox"><div className="foil many" aria-hidden>{Array.from({ length: size }, (_, i) => <i key={i} className={at.get(i)} />)}</div>
    <p className="key"><span><i className="pop" />{w.kMatch}</span><span><i className="near" />{w.kNear}</span><span><i />{w.kRest}</span></p><p className="quiet">{each > 1 ? fill(w.pocketKeyN, { n: each }) : w.pocketKey}</p></div>
}

/** One doubtful line at a time, with what the shop has beside what the list says. */
function Look({ list, ledger, w, lang, said }: { list: Checked[]; ledger: Ledger; w: Words; lang: Lang; said: (c: Checked, same: boolean, now: Checked) => Promise<void> }) {
  const [i, setI] = useState(0), c = list[Math.min(i, list.length - 1)], [now, setNow] = useState({ pack: asPack(c.line), best: c.best! })
  useEffect(() => setNow({ pack: asPack(c.line), best: c.best! }), [c])
  const answer = (same: boolean) => {
    const { pack, verdict } = settle(now.pack, now.best, same, ledger.rows)
    if (verdict.answer === 'NEAR' && verdict.best && same) return setNow({ pack, best: verdict.best }) // one more thing to confirm
    void said(c, verdict.answer === 'MATCH', { line: c.line, answer: same ? verdict.answer : 'NOT_LISTED', best: verdict.best ?? c.best })
  }
  const skip = () => setI((i + 1) % list.length)
  useEffect(() => {
    const f = (e: KeyboardEvent) => { if (e.ctrlKey || e.metaKey || e.altKey || (e.target as HTMLElement).closest('input, select, textarea')) return; const k = e.key.toLowerCase(); if (k === 'y') answer(true); else if (k === 'n') answer(false); else if (k === 's') skip() }
    addEventListener('keydown', f); return () => removeEventListener('keydown', f)
  })
  return <section className="look"><div className="line"><h2>{w.lookTitle}</h2><span>{fill(w.lookOf, { i: Math.min(i, list.length - 1) + 1, n: list.length })}</span></div>
    <div className="cols"><div className="col"><div className="mine"><small>{w.inStock}, {fill(w.shelfLine, { n: c.line.n })}</small><Code text={c.line.batch} /><strong>{c.line.name}</strong><span>{c.line.maker}{c.line.exp && `, ${month(c.line.exp, lang)}`}</span></div>
      <Ask s={now.best} crop="" w={w} lang={lang} answer={same => answer(same)} />
      <div className="line"><button className="plain" onClick={skip}>{w.later}</button><small className="quiet keys">{w.lookKeys}</small></div></div>
      <Evidence s={now.best} exp={now.pack.exp} w={w} lang={lang} /></div>
  </section>
}

function ColumnPicker({ sheet, open, w, run }: { sheet: Sheet; open: boolean; w: Words; run: (c: Columns) => void }) {
  const [cols, setCols] = useState(sheet.cols)
  return <details open={open} className="columnsof"><summary>{w.colsTitle}</summary><p>{w.colsHelp}</p>
    <div className="picks">{FIELDS.map(([f, k]) => <label key={f}>{w[k] as string}<select value={cols[f]} onChange={e => setCols({ ...cols, [f]: +e.target.value })}><option value={-1}>{w.cNone}</option>{sheet.head.map((h, i) => <option key={i} value={i}>{h}</option>)}</select></label>)}</div>
    <div className="tablebox" tabIndex={0}><table><thead><tr>{sheet.head.map((h, i) => <th key={i} scope="col">{h}</th>)}</tr></thead><tbody>{sheet.rows.slice(0, 4).map((r, i) => <tr key={i}>{sheet.head.map((_, j) => <td key={j}>{r[j]}</td>)}</tr>)}</tbody></table></div>
    <button className="main" disabled={cols.batch < 0} onClick={() => run(cols)}>{w.colsRun}</button></details>
}

function NoteSheet({ supplier, items, ledger, w, lang, close }: { supplier: string; items: Checked[]; ledger: Ledger; w: Words; lang: Lang; close: () => void }) {
  const note = writeNote(supplier, items.map(c => ({ line: c.line, row: c.best!.row })), ledger.month), bad = checkNote(note, ledger.rows, new Set(items.map(c => c.line.n)))
  if (bad.length || !note.lines.length) return <section className="form"><p className="notice bad" role="alert">{w.noteBad}</p><button onClick={close}>{w.close}</button></section>
  return <section className="form sheet notesheet"><h1>{w.noteFor}</h1><p className="lead">{supplier || w.noSupplier}</p><p>{new Date().toLocaleDateString(lang === 'ta' ? 'ta-IN' : 'en-IN', { day: 'numeric', month: 'long', year: 'numeric' })}. {w.month} {month(note.list, lang)}.</p><p>{w.noteBody}</p>
    <div className="tablebox"><table><thead><tr>{[w.batch, w.product, w.maker, w.expiry, w.qty, w.listed, w.reasonCol].map(h => <th key={h} scope="col">{h}</th>)}</tr></thead>
      <tbody>{note.lines.map(l => <tr key={l.n}><th scope="row">{l.batch}</th><td>{l.medicine}</td><td>{l.maker}</td><td>{month(l.exp, lang)}</td><td>{l.qty || ''}</td><td>{month(l.listed, lang)}</td><td lang="en">{l.reason}</td></tr>)}</tbody></table></div>
    <p className="quiet">{w.source}</p><p className="signline">{w.shop}. {w.sign}</p>
    <div className="row noprint"><button className="main" onClick={printPage}><Printer aria-hidden />{w.print}</button><button onClick={close}>{w.close}</button></div></section>
}
