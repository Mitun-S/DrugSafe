import { useEffect, useState } from 'react'
import proof from '../../../eval_manifest.json'
import type { Ledger } from '../core/pack.ts'
import { month, type Lang, type Words } from '../i18n.ts'
import { goBack, tamper, update } from '../lists.ts'
import { inApp } from '../phone.ts'
import type { Entry } from '../store.ts'

type Metric = { value: number; mark: number | null; met: boolean | null }
const metrics = proof.metrics as Record<string, Metric>
const methods = proof.tables.methods as Record<string, { recall_at_1pct: number; pr_auc: number }>

/** Share of the app's files already kept on the phone. The cache name ends with how many there are. */
async function saved(): Promise<number> {
  const name = (await caches.keys()).filter(k => k.startsWith('drugsafe-')).at(-1)
  return name ? Math.min(1, (await (await caches.open(name)).keys()).length / +name.split('-')[2]) : 0
}
export function Works({ ledger, w, lang, changed }: { ledger: Ledger; w: Words; lang: Lang; changed: (l: Ledger, found: Entry[]) => void }) {
  const [msg, setMsg] = useState(''), [busy, setBusy] = useState(false), [part, setPart] = useState(0)
  useEffect(() => { if (!('caches' in window)) return; const f = () => void saved().then(setPart); f(); const id = setInterval(f, 1500); return () => clearInterval(id) }, [])
  const act = (f: () => Promise<string>) => async () => { setBusy(true); setMsg(''); try { setMsg(await f()) } catch (e) { setMsg((e as Error).message === 'BAD_SIGNATURE' ? w.refused : String(e)) } setBusy(false) }
  return <div className="works"><h1>{w.w0}</h1>
    <ol className="steps">{([[w.w1, w.w1t], [w.w2, w.w2t], [w.w3, w.w3t], [w.w4, w.w4t]] as const).map(([t, s]) => <li key={t}><h2>{t}</h2><p>{s}</p></li>)}</ol>
    <section><h2>{w.tested}</h2><p>{w.proofIntro}</p>
      <table className="proof"><thead><tr><th></th><th>{w.got}</th><th>{w.markCol}</th></tr></thead><tbody>{Object.entries(w.metrics).map(([id, label]) => { const m = metrics[id]; return <tr key={id}><th scope="row">{label}</th><td><b>{m.value}%</b></td><td>{m.mark}% <span className={m.met ? 'met' : 'missed'}>{m.met ? w.metMark : w.missedMark}</span></td></tr> })}</tbody></table>
      <p>{w.notTested}</p></section>
    <section><h2>{w.vs}</h2><p>{w.vsNote}</p>
      <table className="proof"><thead><tr><th>{w.method}</th><th>{w.caught}</th><th>PR-AUC</th></tr></thead><tbody>{Object.entries(w.methods).map(([id, label]) => <tr key={id}><th scope="row">{label}</th><td><b>{methods[id].recall_at_1pct}%</b></td><td>{methods[id].pr_auc}</td></tr>)}</tbody></table>
      <p className="quiet">{w.proofNote.replace('{c}', proof.code_sha256.slice(0, 8)).replace('{d}', proof.data_sha256.slice(0, 8))}</p></section>
    <section><h2>{w.listNow}</h2><p className="lead">{w.month} {month(ledger.month, lang)}: {ledger.rows.length.toLocaleString('en-IN')} {w.rows}. {w.signed}.</p>
      <div className="row"><button className="main" disabled={busy} onClick={act(async () => { const u = await update(); changed(u.ledger, u.found); return u.added ? `${u.added} ${w.added}.` : w.upToDate })}>{w.update}</button>
        <button disabled={busy} onClick={act(async () => ((await tamper()) ? w.refused : w.notRefused))}>{w.tryIt}: {w.tamper}</button>
        <button disabled={busy} onClick={act(async () => { changed(await goBack(), []); return '' })}>{w.back}</button></div>
      <div className="row"><a className="button" href="#give">{w.passGive}</a><a className="button" href="#take">{w.passTake}</a><a className="button" href="#speed" lang="en">Speed test</a></div>
      <p className="msg" role="status">{msg}</p><p className="quiet">{inApp || part >= 1 ? w.offline : `${w.saving}: ${Math.round(part * 100)}%`}</p></section>
    <section><h2>{w.missing}: {month(ledger.month, lang)}</h2><p lang="en">{ledger.missing.join(', ')}</p></section>
    <section><p>{w.limit}</p><p>{w.source}</p><p>{w.privacy}</p></section>
  </div>
}
