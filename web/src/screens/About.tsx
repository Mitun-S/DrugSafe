import { useEffect, useState } from 'react'
import type { Ledger } from '../core/pack.ts'
import { month, type Lang, type Words } from '../i18n.ts'
import { goBack, tamper, update } from '../lists.ts'
import type { Entry } from '../store.ts'

/** Share of the app's files already kept on the phone. The cache name ends with how many there are. */
async function saved(): Promise<number> {
  const name = (await caches.keys()).filter(k => k.startsWith('drugsafe-')).at(-1)
  return name ? Math.min(1, (await (await caches.open(name)).keys()).length / +name.split('-')[2]) : 0
}
export function About({ ledger, w, lang, changed }: { ledger: Ledger; w: Words; lang: Lang; changed: (l: Ledger, found: Entry[]) => void }) {
  const [msg, setMsg] = useState(''), [busy, setBusy] = useState(false), [part, setPart] = useState(0)
  useEffect(() => { if (!('caches' in window)) return; const f = () => void saved().then(setPart); f(); const id = setInterval(f, 1500); return () => clearInterval(id) }, [])
  const act = (f: () => Promise<string>) => async () => { setBusy(true); setMsg(''); try { setMsg(await f()) } catch (e) { setMsg((e as Error).message === 'BAD_SIGNATURE' ? w.refused : String(e)) } setBusy(false) }
  return <section>
    <div className="card count"><p>{w.month} {month(ledger.month, lang)}</p><p className="huge">{ledger.rows.length.toLocaleString('en-IN')}</p><p>{w.rows} · {w.signed}</p></div>
    <div className="stack">
      <button className="main" disabled={busy} onClick={act(async () => { const u = await update(); changed(u.ledger, u.found); return u.added ? `${u.added} ${w.added}.` : w.upToDate })}>{w.update}</button>
      <button disabled={busy} onClick={act(async () => { changed(await goBack(), []); return '' })}>{w.back}</button>
      <button disabled={busy} onClick={act(async () => ((await tamper()) ? w.refused : w.notRefused))}>{w.tamper}</button>
      {msg && <p className="notice" role="status">{msg}</p>}
      <p className="quiet">{part >= 1 ? w.offline : `${w.saving}: ${Math.round(part * 100)}%`}</p>
    </div>
    <div className="card"><h2>{w.missing}: {month(ledger.month, lang)}</h2><p lang="en">{ledger.missing.join(', ')}</p></div>
    <div className="card"><p>{w.limit}</p><p>{w.source}</p><p>{w.privacy}</p></div>
  </section>
}
