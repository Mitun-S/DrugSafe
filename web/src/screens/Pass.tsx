import { FileDown, FileUp } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { drawCode, look, readCodes } from '../codes.ts'
import type { Ledger } from '../core/pack.ts'
import { Receiver, sender } from '../core/relay.ts'
import { fill, month, type Lang, type Words } from '../i18n.ts'
import { give, receive } from '../lists.ts'
import type { Entry } from '../store.ts'

const RATE = 8 // codes a second
type Said = { good: boolean; text: string }

/** Shows the newest signed list as a code that keeps changing. */
export function Give({ ledger, w, lang }: { ledger: Ledger; w: Words; lang: Lang }) {
  const canvas = useRef<HTMLCanvasElement>(null)
  const [packet, setPacket] = useState<Uint8Array | null | undefined>(undefined), [on, setOn] = useState(false), [failed, setFailed] = useState(false)
  useEffect(() => { give(ledger).then(p => setPacket(p), () => setFailed(true)) }, [ledger])
  useEffect(() => {
    if (!on || !packet) return
    let gone = false, lock: WakeLockSentinel | undefined
    canvas.current?.scrollIntoView({ block: 'center' })
    navigator.wakeLock?.request('screen').then(l => { if (gone) void l.release(); else lock = l }, () => {})
    void (async () => {
      const s = await sender(packet)
      for (let i = 0; !gone; i++) {
        const t = performance.now(), { size, dots } = await drawCode(s.frame(i)), c = canvas.current
        if (!c) break
        const quiet = 4, k = Math.max(2, Math.floor(1100 / (size + quiet * 2)))
        c.width = c.height = (size + quiet * 2) * k
        const x = c.getContext('2d')!
        x.fillStyle = '#fff'; x.fillRect(0, 0, c.width, c.height); x.fillStyle = '#000'
        for (let y = 0; y < size; y++) for (let z = 0; z < size; z++) if (!dots[y * size + z]) x.fillRect((z + quiet) * k, (y + quiet) * k, k, k)
        await new Promise(r => setTimeout(r, Math.max(0, 1000 / RATE - (performance.now() - t))))
      }
    })().catch(() => { if (!gone) { setOn(false); setFailed(true) } })
    return () => { gone = true; void lock?.release() }
  }, [on, packet])
  function save() {
    const a = document.createElement('a'), url = URL.createObjectURL(new Blob([packet as BlobPart]))
    a.href = url; a.download = `drugsafe-${ledger.month}.dslist`; a.click(); setTimeout(() => URL.revokeObjectURL(url), 5000)
  }
  return <section className="pass"><h1>{w.passGive}</h1>
    {packet === null ? <p className="lead">{w.giveNothing}</p> : <>
      <p className="lead">{fill(w.giveHow, { m: month(ledger.month, lang) })}</p>
      {on ? <canvas ref={canvas} className="moving" role="img" aria-label={w.giveAlt} /> : <p>{w.flicker}</p>}
      {failed && <p className="msg" role="alert">{w.failed}</p>}
      <div className="row"><button className="main" disabled={!packet} onClick={() => { setFailed(false); setOn(!on) }}>{on ? w.stop : w.showCode}</button>
        <button disabled={!packet} onClick={save}><FileDown aria-hidden />{w.asFile}</button></div>
      <p className="quiet">{w.giveSafe}</p></>}
  </section>
}

/** Collects the moving code from another phone, or opens a list file. The seal is checked here, not taken on trust. */
export function Take({ ledger, w, lang, changed }: { ledger: Ledger; w: Words; lang: Lang; changed: (l: Ledger, f: Entry[]) => void }) {
  const video = useRef<HTMLVideoElement>(null), file = useRef<HTMLInputElement>(null)
  const [camera, setCamera] = useState<'wait' | 'on' | 'off'>('wait'), [part, setPart] = useState([0, 0]), [said, setSaid] = useState<Said | null>(null)
  async function finish(packet: Uint8Array) {
    try {
      const u = await receive(packet, ledger)
      changed(u.ledger, u.found)
      setSaid({ good: true, text: fill(w.took, { m: month(u.ledger.month, lang), n: u.added.toLocaleString('en-IN') }) })
    } catch (e) {
      const why = (e as Error).message
      setSaid({ good: false, text: why === 'BAD_SIGNATURE' ? w.refused : why === 'OLD' ? fill(w.takeOld, { m: month(ledger.month, lang) }) : why === 'GAP' ? w.takeGap : why === 'BAD_FRAMES' ? w.failed : w.takeOther })
    }
  }
  const done = useRef(finish); done.current = finish
  const over = said !== null
  useEffect(() => {
    if (over) return
    let gone = false, stream: MediaStream | undefined
    const into = new Receiver()
    setPart([0, 0])
    navigator.mediaDevices?.getUserMedia({ video: { facingMode: 'environment', width: { ideal: 1280 }, height: { ideal: 720 } } }).then(async s => {
      if (gone) return s.getTracks().forEach(t => t.stop())
      stream = s; video.current!.srcObject = s; setCamera('on')
      while (!gone) {
        const img = video.current && look(video.current, 960)
        if (img) for (const c of await readCodes(img, true)) {
          const packet = await into.add(c.bytes)
          if (gone) return
          if (packet) { setPart([1, 1]); return void done.current(packet) }
          setPart([into.got, into.blocks])
        }
        await new Promise(r => setTimeout(r, 30))
      }
    }).catch(e => { if (!gone) { if (e?.name === 'RelayError' || (e as Error)?.message === 'BAD_FRAMES') setSaid({ good: false, text: w.failed }); else setCamera('off') } }) ?? setCamera('off')
    return () => { gone = true; stream?.getTracks().forEach(t => t.stop()) }
  }, [over])
  const [got, all] = part
  return <section className="pass"><h1>{w.passTake}</h1>
    {said ? <><p className={said.good ? 'lead' : 'notice bad'} role="status">{said.text}</p><div className="row">{said.good ? <a className="button" href="#home">{w.home}</a> : <button onClick={() => setSaid(null)}>{w.takeAgain}</button>}</div></> : <>
      <p className="lead">{w.takeHow}</p>
      <div className={`eye square ${camera}`}>{camera === 'off' ? <p>{w.takeNoCamera}</p> : <video ref={video} autoPlay playsInline muted />}</div>
      <div className="fill" role="progressbar" aria-valuemin={0} aria-valuemax={100} aria-valuenow={all ? Math.round((100 * got) / all) : 0} aria-label={w.passTake}>{Array.from({ length: Math.min(all || 40, 120) }, (_, i) => <i key={i} className={i < got * Math.min(1, 120 / (all || 1)) ? 'full' : ''} />)}</div>
      <div className="row"><button onClick={() => file.current!.click()}><FileUp aria-hidden />{w.openFile}</button></div></>}
    <input ref={file} type="file" hidden onChange={async e => { const f = e.target.files?.[0]; e.target.value = ''; if (f) await finish(f.size > 3e6 ? new Uint8Array() : new Uint8Array(await f.arrayBuffer())) }} />
  </section>
}
