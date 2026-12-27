import { useCallback, useEffect, useState } from 'react'
import { current, finding, sync, toShare, turnOff, turnOn, type Share, type State } from '../share.ts'
import type { Entry } from '../store.ts'
import { fill, type Lang, type Words } from '../i18n.ts'

export function Sharing({ entries, w, lang }: { entries: Entry[]; w: Words; lang: Lang }) {
  const [share, setShare] = useState<Share | undefined>(), [state, setState] = useState<State | null>(null), [open, setOpen] = useState(false), [bad, setBad] = useState(''), [busy, setBusy] = useState(false)
  const run = useCallback(async () => { setState(await sync()); setShare(await current()) }, [])
  useEffect(() => { void run(); const id = setInterval(() => void run(), 60_000); addEventListener('online', run); return () => { clearInterval(id); removeEventListener('online', run) } }, [entries, run])
  async function on(key: string) {
    setBusy(true); setBad('')
    try { setShare(await turnOn(key)); setOpen(false); await run() } catch (e) { setBad((e as Error).message === 'key' ? w.shareBadKey : w.shareNoServer) }
    setBusy(false)
  }
  const first = toShare(entries, share?.madeUp ?? false)[0]
  return <section className="sharing"><h2>{w.shareHead}</h2>
    {share?.on ? <>
      <p role="status"><b>{fill(w.shareOn, { s: share.name })}</b> {state?.problem ? { offline: w.shareOffline, key: w.shareBadKey, server: w.shareNoServer }[state.problem] : state && !state.waiting ? w.shareAll : ''} {state && state.waiting > 0 ? fill(w.shareWait, { n: state.waiting }) : ''}</p>
      {share.last && <p className="quiet">{w.shareLast} {new Date(share.last).toLocaleString(lang === 'ta' ? 'ta-IN' : 'en-IN', { day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' })}</p>}
      <div className="row"><button onClick={() => void run()}>{w.shareNow}</button><button onClick={async () => { setShare(await turnOff()); setState(null) }}>{w.shareStop}</button></div></>
      : <><p>{w.shareOff}</p><p className="quiet">{w.shareWhat}</p>
        {open ? <form className="form" onSubmit={e => { e.preventDefault(); void on(String(new FormData(e.currentTarget).get('k'))) }}><label>{w.shareKey}<input name="k" required autoComplete="off" spellCheck={false} maxLength={80} /></label>{bad && <p className="msg" role="alert">{bad}</p>}<div className="row"><button type="button" onClick={() => setOpen(false)}>{w.close}</button><button className="main" disabled={busy}>{w.shareStart}</button></div></form>
          : <button onClick={() => setOpen(true)}>{w.shareStart}</button>}</>}
    {first && <details><summary>{w.shareSee}</summary><pre lang="en">{JSON.stringify(finding(first), null, 1)}</pre></details>}
  </section>
}
