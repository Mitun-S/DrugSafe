import { useEffect, useState } from 'react'
import type { Result } from '../App.tsx'
import type { Ledger } from '../core/pack.ts'
import { differing, type Scored } from '../core/score.ts'
import { decide, type Verdict } from '../core/verdict.ts'
import { month, type Lang, type Words } from '../i18n.ts'
import { speak } from '../voice.ts'

/** A batch code as tiles, with the doubtful places marked. */
export const Code = ({ text, mark = [] }: { text: string; mark?: number[] }) =>
  <span className="tiles" aria-label={text}>{[...text].map((c, i) => <b key={i} aria-hidden className={mark.includes(i) ? 'mark' : ''}>{c}</b>)}</span>

type Props = { result: Result; ledger: Ledger; w: Words; lang: Lang; keep: (r: Result) => Promise<unknown>; record: (r: Result) => void; again: () => void }
export function VerdictScreen({ result, ledger, w, lang, keep, record, again }: Props) {
  const [now, setNow] = useState(result)
  const [kept, setKept] = useState(false)
  const [mute, setMute] = useState(false)
  const v = now.verdict, b = v.best, fake = b?.row.kind === 'S' && v.answer === 'MATCH'
  const says = fake ? w.saysS : w[`says${v.answer}`]
  const say = async () => setMute(!(await speak(lang, fake ? 'spurious' : v.answer.toLowerCase(), `${w[v.answer]}. ${says}`)))
  useEffect(() => { void say() }, [v.answer, lang]) // eslint-disable-line

  function answer(same: boolean, s: Scored) {
    const batchDone = s.batch === 'exact'
    if (!same) { // the person looked and it is another code: leave this row out and decide again
      const rest = ledger.rows.filter(r => r.id !== s.row.id)
      const verdict = decide(now.pack, rest, undefined, now.pack.spots)
      return setNow({ ...now, verdict: verdict.answer === 'MATCH' ? verdict : { answer: 'NOT_LISTED', best: null, others: verdict.others } })
    }
    const pack = batchDone ? { ...now.pack, exp: s.row.exp } : { ...now.pack, batches: [s.row.batch.toUpperCase()], spots: [] }
    setNow({ ...now, pack, verdict: decide(pack, ledger.rows) })
  }
  return <section className={`verdict ${v.answer}`}>
    <div className="stamp" role="status">
      <h1>{w[v.answer]}</h1><p>{says}</p>
      <div className="line"><span>{w.time}: <b>{Math.max(now.seconds, 0.1).toFixed(1)} {w.seconds}</b></span><button onClick={say}>{w.hear}</button></div>
      {mute && lang === 'ta' && <small>{w.noVoice}</small>}
    </div>
    {v.answer === 'NEAR' && b && <Ask s={b} v={v} crop={now.crop} w={w} lang={lang} answer={answer} />}
    {b && v.answer === 'MATCH' && <div className="card">
      <h2>{w.why}</h2><p className="big">{w.reasons[b.row.group]}</p><p className="quiet">{w.official}: {b.row.reason}</p>
      <h2>{w.do}</h2><p>{w.doShop}</p><p>{w.doPatient}</p>
    </div>}
    {b && <Compare s={b} now={now} w={w} lang={lang} />}
    {v.answer === 'NOT_LISTED' && now.pack.batches[0] && <div className="card"><h2>{w.read}</h2>{now.crop && <img className="crop" src={now.crop} alt="" />}<Code text={now.pack.batches[0]} />{now.pack.exp && <p>{w.expiry}: {month(now.pack.exp, lang)}</p>}</div>}
    {v.answer === 'NOT_LISTED' && ledger.missing.length > 0 && <div className="card"><p><b>{ledger.missing.length} {w.states} {month(ledger.month, lang)}.</b> {w.statesNote}</p><p className="quiet" lang="en">{ledger.missing.join(', ')}</p><p>{w.doPatient}</p></div>}
    <div className="stack">
      {v.answer === 'MATCH' && <button className="main" onClick={() => record(now)}>{w.record}</button>}
      {v.answer !== 'UNREAD' && (kept ? <p className="quiet">{w.kept}</p> : <button onClick={async () => { await keep(now); setKept(true) }}>{w.keep}</button>)}
      <button className={v.answer === 'MATCH' ? '' : 'main'} onClick={again}>{w.again}</button>
    </div>
    {result.pack.spots?.length ? <How result={result} w={w} /> : null}
  </section>
}

function Ask({ s, v, crop, w, lang, answer }: { s: Scored; v: Verdict; crop: string; w: Words; lang: Lang; answer: (same: boolean, s: Scored) => void }) {
  const exact = s.batch === 'exact', mark = exact ? [] : differing(s.read, s.row.batch)
  const back = exact ? [] : differing(s.row.batch, s.read)
  const one = mark.length === 1 && back.length === 1
  return <div className="card ask">
    {crop && <img className="crop" src={crop} alt="" />}
    <h2>{exact ? `${w.askExp} ${month(s.row.exp, lang)}?` : one ? w.askChar : w.askBatch}</h2>
    {!exact && <Code text={s.row.batch.toUpperCase()} mark={mark} />}
    <div className="row">
      {one ? <><button className="main code" onClick={() => answer(true, s)}>{s.row.batch.toUpperCase()[mark[0]]}</button><button className="main code" onClick={() => answer(false, s)}>{s.read[back[0]]}</button></>
        : <><button className="main" onClick={() => answer(true, s)}>{w.yesSame}</button><button className="main" onClick={() => answer(false, s)}>{w.noDiff}</button></>}
    </div>
    {v.others.length > 0 && <small className="quiet">{w.cantTell}: {w.doPatient}</small>}
  </div>
}

function Compare({ s, now, w, lang }: { s: Scored; now: Result; w: Words; lang: Lang }) {
  const ok = { found: w.agree, not_found: w.unseen, missing: w.unseen, same: w.agree, digit: w.differ, different: w.differ }
  const rows = [
    [w.batch, <Code key="b" text={s.row.batch} mark={s.batch === 'exact' ? [] : differing(s.read, s.row.batch)} />, s.read, s.batch === 'exact' ? w.agree : w.differ],
    [w.expiry, month(s.row.exp, lang) || '?', month(now.pack.exp, lang) || '?', ok[s.exp]],
    [w.maker, s.row.maker, '', ok[s.maker]], [w.product, s.row.product, '', ok[s.product]],
  ] as const
  return <div className="card"><h2>{w.onList}</h2><dl>{rows.map(([k, listed, pack, good]) => <div key={k}><dt>{k}</dt><dd>{listed}<small className={good === w.agree ? 'yes' : ''}>{w.onPack}: {pack && good !== w.agree ? `${pack}, ` : ''}{good}</small></dd></div>)}</dl>
    <p className="quiet">{w.listed} {s.row.months.map(m => month(m, lang)).join(', ')} · {w.by} {s.row.lab}</p></div>
}

/** The picture check, shown: how likely the photo is to say each listed batch. */
function How({ result, w }: { result: Result; w: Words }) {
  const v = result.verdict, list = [v.best, ...v.others].filter((s): s is Scored => !!s && s.batch !== 'exact' && s.margin !== undefined)
  const share = (m: number) => Math.min(100, Math.exp(m) * 100), show = (m: number) => { const p = share(m); return p >= 1 ? `${p.toFixed(0)}%` : p >= 0.01 ? `${p.toFixed(2)}%` : '< 0.01%' }
  return <details className="card"><summary>{w.how}</summary>
    <p>{w.read}: <Code text={v.best?.read ?? result.pack.batches[0] ?? ''} /></p>
    {list.length > 0 && <><h2>{w.fits}</h2><ul className="fits">{list.map(s => <li key={s.row.id}><span className="code">{s.row.batch}</span><i style={{ width: `${Math.max(1, share(s.margin!)) * 0.5}%` }} /><span>{show(s.margin!)}</span></li>)}</ul></>}
  </details>
}
