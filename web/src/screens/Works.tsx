import { useEffect, useState } from 'react'
import scores from '../../../eval/match_results.json'
import type { Ledger } from '../core/pack.ts'
import { month, type Lang, type Words } from '../i18n.ts'
import { goBack, tamper, update } from '../lists.ts'
import type { Entry } from '../store.ts'

const ours = scores.methods['ours: batch, expiry, maker, product']
const PDF = 99.5 // June 2025, held out: docs/VALIDATION.md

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
    <section><h2>{w.tested}</h2><dl className="scores">{([[ours.listed_match_or_near, w.t1], [ours.not_listed_false_match, w.t2], [PDF, w.t3]] as const).map(([n, t]) => <div key={t}><dt>{t}</dt><dd>{n}%</dd></div>)}</dl><p>{w.notTested}</p></section>
    <section><h2>{w.listNow}</h2><p className="lead">{w.month} {month(ledger.month, lang)}: {ledger.rows.length.toLocaleString('en-IN')} {w.rows}. {w.signed}.</p>
      <div className="row"><button className="main" disabled={busy} onClick={act(async () => { const u = await update(); changed(u.ledger, u.found); return u.added ? `${u.added} ${w.added}.` : w.upToDate })}>{w.update}</button>
        <button disabled={busy} onClick={act(async () => ((await tamper()) ? w.refused : w.notRefused))}>{w.tryIt}: {w.tamper}</button>
        <button disabled={busy} onClick={act(async () => { changed(await goBack(), []); return '' })}>{w.back}</button></div>
      <p className="msg" role="status">{msg}</p><p className="quiet">{part >= 1 ? w.offline : `${w.saving}: ${Math.round(part * 100)}%`}</p></section>
    <section><h2>{w.missing}: {month(ledger.month, lang)}</h2><p lang="en">{ledger.missing.join(', ')}</p></section>
    <section><p>{w.limit}</p><p>{w.source}</p><p>{w.privacy}</p></section>
  </div>
}
