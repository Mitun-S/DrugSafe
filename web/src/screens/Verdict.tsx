import { Volume2 } from 'lucide-react'
import { useEffect, useState } from 'react'
import type { Result } from '../App.tsx'
import type { Ledger } from '../core/pack.ts'
import type { Spot } from '../core/fields.ts'
import { differing, type Pack, type Row, type Scored } from '../core/score.ts'
import { decide, type Verdict } from '../core/verdict.ts'
import { fill, month, type Lang, type Words } from '../i18n.ts'
import { Code, Pocket } from '../ui.tsx'
import { speak } from '../voice.ts'
import type { Start } from './Scan.tsx'

/** What the person still has to confirm about the closest listed batch. */
const question = (s: Scored) => (s.batch !== 'exact' ? 'batch' : s.row.exp && s.exp !== 'same' ? 'expiry' : 'name')

type Asked = Pack & { spots?: Spot[] }
/** What the answer to the question changes: the pack, the verdict, or both. */
export function settle<P extends Asked>(pack: P, s: Scored, same: boolean, rows: Row[]): { pack: P; verdict: Verdict } {
  const step = question(s)
  if (!same) { // the person looked and it is another pack: leave this row out and decide again
    const verdict = decide(pack, rows.filter(r => r.id !== s.row.id), undefined, pack.spots)
    return { pack, verdict: verdict.answer === 'MATCH' ? verdict : { answer: 'NOT_LISTED', best: null, others: verdict.others } }
  }
  const next: P = step === 'batch' ? { ...pack, batches: [s.row.batch.toUpperCase()], spots: [] } : step === 'expiry' ? { ...pack, exp: s.row.exp } : { ...pack, text: `${s.row.product} ${s.row.brand} ${s.row.maker}` }
  const verdict = decide(next, [s.row])
  // batch, expiry and name were each confirmed by eye: that is a match even when the row holds too few words to score
  return { pack: next, verdict: step === 'name' && verdict.best ? { ...verdict, answer: 'MATCH' } : verdict }
}

type Props = { result: Result; ledger: Ledger; w: Words; lang: Lang; keep: (r: Result) => Promise<unknown>; record: (r: Result) => void; again: () => void; fix: (s: Start) => void }
export function VerdictScreen({ result, ledger, w, lang, keep, record, again, fix }: Props) {
  const [now, setNow] = useState(result), [kept, setKept] = useState(false), [mute, setMute] = useState(false)
  const v = now.verdict, b = v.best, fake = b?.row.kind === 'S' && v.answer === 'MATCH'
  const says = fake ? w.saysS : w[`says${v.answer}`]
  const say = async () => setMute(!(await speak(lang, fake ? 'spurious' : v.answer.toLowerCase(), `${w[v.answer]}. ${says}`)))
  useEffect(() => { void say(); return () => window.speechSynthesis?.cancel() }, [v.answer, lang]) // eslint-disable-line

  const answer = (same: boolean, s: Scored) => setNow({ ...now, ...settle(now.pack, s, same, ledger.rows) })
  const state = v.answer === 'MATCH' ? 'popped' : v.answer === 'NEAR' ? 'dented' : v.answer === 'NOT_LISTED' ? 'sealed' : 'empty'
  return <div className={`verdict ${v.answer}`}>
    <section className="stamp">
      <Pocket key={state} state={state} />
      <div role="status"><h1>{w[v.answer]}</h1><p>{says}</p></div>
      <div className="line"><span>{w.time}: <b>{Math.max(now.seconds, 0.1).toFixed(1)} {w.seconds}</b></span><button onClick={say}><Volume2 aria-hidden />{w.hear}</button></div>
      {mute && lang === 'ta' && <small>{w.noVoice}</small>}
    </section>
    <div className="cols">
      <div className="col">
        {v.answer === 'NEAR' && b && <Ask s={b} crop={now.crop} w={w} lang={lang} answer={answer} />}
        {b && v.answer === 'MATCH' && <section><h2>{w.why}</h2><p className="lead">{w.reasons[b.row.group]}</p><p className="quiet">{w.official}: <span lang="en">{b.row.reason}</span></p></section>}
        {v.answer === 'MATCH' && <section><h2>{w.do}</h2><p>{w.doShop}</p><p>{w.doPatient}</p></section>}
        {v.answer === 'NOT_LISTED' && <section><h2>{w.read}</h2>{now.crop && <img className="crop" src={now.crop} alt="" />}{now.pack.batches[0] && <Code big text={now.pack.batches[0]} />}{now.pack.exp && <p>{w.expiry}: {month(now.pack.exp, lang)}</p>}</section>}
        {v.answer === 'NOT_LISTED' && ledger.missing.length > 0 && <section><p>{fill(w.silent, { n: ledger.missing.length, m: month(ledger.month, lang) })} {w.statesNote}</p><p>{w.doPatient}</p></section>}
        <div className="stack">
          {v.answer === 'MATCH' && <button className="main" onClick={() => record(now)}>{w.record}</button>}
          {v.answer !== 'UNREAD' && (kept ? <p className="quiet" role="status">{w.kept}</p> : <button onClick={async () => { await keep(now); setKept(true) }}>{w.keep}</button>)}
          <button onClick={() => fix({ b: now.pack.batches[0] ?? '', e: now.pack.exp, t: result.photo ? '' : result.pack.text })}>{w.fix}</button>
          <button className={v.answer === 'MATCH' || v.answer === 'NEAR' ? '' : 'main'} onClick={again}>{w.again}</button>
        </div>
      </div>
      <div className="col">
        {b && <Evidence s={b} exp={now.pack.exp} w={w} lang={lang} />}
        {now.photo && <Photo result={now} w={w} />}
        <Fits result={result} w={w} />
      </div>
    </div>
  </div>
}

export function Ask({ s, crop, w, lang, answer }: { s: Scored; crop: string; w: Words; lang: Lang; answer: (same: boolean, s: Scored) => void }) {
  const step = question(s), mark = step === 'batch' ? differing(s.read, s.row.batch) : [], back = step === 'batch' ? differing(s.row.batch, s.read) : []
  const one = mark.length === 1 && back.length === 1
  return <section className="ask">
    <h2>{step === 'expiry' ? `${w.askExp} ${month(s.row.exp, lang)}?` : step === 'name' ? w.askName : one ? w.askChar : w.askBatch}</h2>
    {crop && step !== 'name' && <img className="crop" src={crop} alt={w.photo} />}
    {step === 'batch' && <Code big text={s.row.batch.toUpperCase()} mark={mark} />}
    {step === 'name' && <p className="lead">{s.row.product}<br /><small>{s.row.maker}</small></p>}
    <div className="row">
      {one ? <><button className="main char" onClick={() => answer(true, s)}>{s.row.batch.toUpperCase()[mark[0]]}</button><button className="main char" onClick={() => answer(false, s)}>{s.read[back[0]]}</button></>
        : <><button className="main" onClick={() => answer(true, s)}>{w.yesSame}</button><button className="main" onClick={() => answer(false, s)}>{w.noDiff}</button></>}
    </div>
    <p className="quiet">{w.cantTell}? {w.doPatient}</p>
  </section>
}

/** Each field's points, laid end to end, from the batch to the total. */
export function Evidence({ s, exp: onPack, w, lang }: { s: Scored; exp: string; w: Words; lang: Lang }) {
  const { exp, maker, product } = s.points
  const seen = { found: w.agree, not_found: w.unseen, missing: w.unseen, same: w.agree, digit: w.differ, different: w.differ }
  const rows = [
    { k: w.batch, listed: <Code text={s.row.batch} mark={s.batch === 'exact' ? [] : differing(s.read, s.row.batch)} />, pack: s.batch === 'exact' ? w.agree : `${w.differ}: ${s.read}`, p: s.total - exp - maker - product },
    { k: w.expiry, listed: month(s.row.exp, lang) || '?', pack: seen[s.exp] + (onPack && s.exp !== 'same' ? `: ${month(onPack, lang)}` : ''), p: exp },
    { k: w.maker, listed: s.row.maker, pack: seen[s.maker], p: maker }, { k: w.product, listed: s.row.product, pack: seen[s.product], p: product },
  ]
  let sum = 0
  const runs = rows.map(r => [sum, (sum += r.p)]), low = Math.min(0, ...runs.flat()), span = Math.max(1, ...runs.flat()) - low
  const show = (n: number) => (n > 0 ? '+' : n < 0 ? '\u2212' : '') + Math.abs(n).toFixed(1)
  return <section className="evidence"><h2>{w.evidence}</h2>
    <ul>{rows.map((r, i) => <li key={r.k}><div><span>{r.k}</span><strong>{r.listed}</strong><small>{w.onPack}: {r.pack}</small></div>
      <div className="lane"><i className={r.p < 0 ? 'less' : ''} style={{ left: `${((Math.min(...runs[i]) - low) / span) * 100}%`, width: `${(Math.abs(r.p) / span) * 100}%` }} /></div><b>{show(r.p)}</b></li>)}
      <li className="sum"><div><span>{w.total}</span></div><div className="lane"><i style={{ left: `${(-low / span) * 100}%`, width: `${(Math.max(0, sum) / span) * 100}%` }} /></div><b>{show(sum)}</b></li></ul>
    <p className="quiet">{w.evidenceNote}</p>
    <p>{w.listed} {s.row.months.map(m => month(m, lang)).join(', ')}. {w.by}: {s.row.lab}.</p>
  </section>
}

function Photo({ result, w }: { result: Result; w: Words }) {
  const { boxes = [], size, spots } = result.pack, hit = spots?.[0]?.line.quad.join()
  return <section><h2>{w.photo}</h2><div className="shot"><img src={result.photo} alt={w.photo} />
    {size && <svg viewBox={`0 0 ${size[0]} ${size[1]}`} preserveAspectRatio="xMidYMid meet" aria-hidden>{boxes.map((q, i) => <polygon key={i} className={q.join() === hit ? 'hit' : ''} points={q.map(p => p.join()).join(' ')} />)}</svg>}</div>
    <p className="quiet">{w.boxes}: {boxes.length}. {w.privacy}</p></section>
}

/** The picture check, shown: how likely the photo is to say each listed batch. */
function Fits({ result, w }: { result: Result; w: Words }) {
  const v = result.verdict, list = [v.best, ...v.others].filter((s): s is Scored => !!s && s.batch !== 'exact' && s.margin !== undefined)
  if (!list.length) return null
  const share = (m: number) => Math.min(100, Math.exp(m) * 100), show = (m: number) => { const p = share(m); return p >= 1 ? `${p.toFixed(0)}%` : p >= 0.01 ? `${p.toFixed(2)}%` : '< 0.01%' }
  return <section><h2>{w.fits}</h2><ul className="fits">{list.map(s => <li key={s.row.id}><Code text={s.row.batch} /><span className="lane"><i style={{ left: 0, width: `${Math.max(1, share(s.margin!))}%` }} /></span><b>{show(s.margin!)}</b></li>)}</ul></section>
}
