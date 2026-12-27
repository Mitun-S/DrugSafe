import { Camera, ImageUp, Keyboard } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import type { Result } from '../App.tsx'
import { look, readCodes } from '../codes.ts'
import { packCode, type PackCode } from '../core/gs1.ts'
import { quality, type Img } from '../core/ocr.ts'
import { isFrame } from '../core/relay.ts'
import { type Words } from '../i18n.ts'
import { readPhoto, ready as readerReady } from '../reader.ts'

const FRAME = { w: 0.92, h: 0.62 } // share of the camera picture that is read

export function Scan({ w, ready, type, take, check }: { w: Words; ready: boolean; type: (s: Partial<Start>) => void; take: () => void; check: (p: Result['pack'], seconds: number, photo?: string, crop?: string) => void }) {
  const video = useRef<HTMLVideoElement>(null), file = useRef<HTMLInputElement>(null)
  const [camera, setCamera] = useState<'wait' | 'on' | 'off'>('wait')
  const [loaded, setLoaded] = useState(false)
  const [busy, setBusy] = useState('') // the photo being read
  const [tip, setTip] = useState(''), [code, setCode] = useState<Extract<PackCode, { kind: 'text' }> | null>(null)
  const shut = useRef('') // a code the person closed does not come back
  /** The GS1 code on the pack, when there is one. Any other code is shown as text. */
  function use(img: ImageData): Promise<Extract<PackCode, { kind: 'gs1' }> | null> {
    return readCodes(img).then(found => {
      if (found.some(c => isFrame(c.bytes))) { take(); return null }
      const all = found.map(packCode), g = all.find(c => c.kind === 'gs1'), t = all.find(c => c.kind === 'text' && /[^\d]/.test(c.text))
      if (!g && t?.kind === 'text' && t.text !== shut.current) setCode(t)
      return g?.kind === 'gs1' ? g : null
    }, () => null) // without the code reader the print is still read
  }
  const now = useRef({ use, check }); now.current = { use, check }

  useEffect(() => { readerReady.then(() => setLoaded(true), e => setTip(String(e.message))) }, [])
  useEffect(() => {
    let stream: MediaStream | undefined, gone = false
    navigator.mediaDevices?.getUserMedia({ video: { facingMode: 'environment', width: { ideal: 1920 }, height: { ideal: 1080 } } }).then(s => {
      if (gone) return s.getTracks().forEach(t => t.stop())
      stream = s; video.current!.srcObject = s; setCamera('on')
    }, () => setCamera('off')) ?? setCamera('off')
    return () => { gone = true; stream?.getTracks().forEach(t => t.stop()) }
  }, [])
  useEffect(() => { // look at a small copy twice a second and say what to fix
    if (camera !== 'on' || busy) return
    const id = setInterval(() => { const v = video.current; if (!v?.videoWidth) return; const q = quality(pixels(v, v.videoWidth, v.videoHeight, 480, true).img); setTip(q.dark ? w.dark : q.glare ? w.glare : q.blur ? w.blur : '') }, 600)
    return () => clearInterval(id)
  }, [camera, busy, w])

  useEffect(() => { // watch for a code on the pack while the camera is open
    if (camera !== 'on' || busy) return
    let gone = false
    void (async () => {
      while (!gone) {
        const t = performance.now(), img = video.current && look(video.current, 1280), g = img && await now.current.use(img)
        if (gone) return
        if (g) return now.current.check({ batches: [g.batch], exp: g.exp, text: '' }, (performance.now() - t) / 1000)
        await new Promise(r => setTimeout(r, 350))
      }
    })()
    return () => { gone = true }
  }, [camera, busy])

  async function run(src: CanvasImageSource, sw: number, sh: number, framed: boolean) {
    const t = performance.now(), { img, canvas } = pixels(src, sw, sh, 1280, framed)
    setBusy(canvas.toDataURL('image/jpeg', 0.7)); setTip('')
    try {
      const [read, g] = [await readPhoto(img), await use(img as ImageData)], f = g ? { ...read, batches: [g.batch], exp: g.exp || read.exp, spots: [] } : read // the printed code is exact, so it goes before the letters
      check(f, (performance.now() - t) / 1000, canvas.toDataURL('image/jpeg', 0.6), cut(canvas, read))
    } catch { setTip(w.failed) }
    setBusy('')
  }
  async function pick(f?: File) {
    if (!f) return
    try { const b = await createImageBitmap(f); await run(b, b.width, b.height, false) } catch { setTip(w.failed) }
  }
  const can = ready && loaded && !busy
  return <section className="scan"><h1>{w.scanPack}</h1>
    <div className={`eye ${camera}`}>
      {camera === 'off' ? <p>{w.noCamera}</p> : <video ref={video} autoPlay playsInline muted />}
      {busy && <img src={busy} alt="" />}
      {camera === 'on' && !busy && <div className="frame"><span>{w.frame}</span></div>}
      {(busy || !loaded || !ready) && <p className="working" role="status">{busy ? w.reading : w.getting}</p>}
    </div>
    <p className="tip" role="status">{tip || w.privacy}</p>
    {code && <div className="codetext" role="status"><h2>{w.codeSays}</h2><p>{code.text}</p><p className="quiet">{code.batch ? w.codeLabel : w.codeNoBatch}</p>
      <div className="row">{code.batch && <button className="main" onClick={() => type({ b: code.batch, e: code.exp })}>{w.codeUse}</button>}<button onClick={() => { shut.current = code.text; setCode(null) }}>{w.close}</button></div></div>}
    <div className="row">
      <button onClick={() => file.current!.click()} disabled={!can}><ImageUp aria-hidden />{w.gallery}</button>
      <button className="main" disabled={!can || camera !== 'on'} onClick={() => run(video.current!, video.current!.videoWidth, video.current!.videoHeight, true)}><Camera aria-hidden />{w.take}</button>
      <button onClick={() => type({})}><Keyboard aria-hidden />{w.type}</button>
    </div>
    <input ref={file} type="file" accept="image/*" hidden onChange={e => { void pick(e.target.files?.[0]); e.target.value = '' }} />
  </section>
}

export type Start = { b: string; e: string; t: string }
export function Typed({ w, start, check, close }: { w: Words; start: Start; check: (p: Result['pack'], s: number) => void; close: () => void }) {
  return <form className="form typed" onSubmit={e => { e.preventDefault(); const t = performance.now(), d = new FormData(e.currentTarget); check({ batches: [String(d.get('b')).toUpperCase()], exp: String(d.get('e')), text: String(d.get('t')) }, (performance.now() - t) / 1000) }}>
    <h1>{w.typePack}</h1><p>{w.typeHelp}</p>
    <label>{w.batch}<input name="b" required autoFocus maxLength={40} defaultValue={start.b} autoCapitalize="characters" autoComplete="off" spellCheck={false} className="code" /></label>
    <label>{w.expiry}<input name="e" type="month" min="2015-01" max="2040-12" defaultValue={start.e} /></label>
    <label>{w.typeText}<input name="t" autoComplete="off" maxLength={200} defaultValue={start.t} /></label>
    <div className="row"><button type="button" onClick={close}>{w.close}</button><button className="main">{w.find}</button></div>
  </form>
}

/** Copy the picture, or only the guide frame of it, no longer than `max` on its long side. */
function pixels(src: CanvasImageSource, sw: number, sh: number, max: number, framed: boolean) {
  const cw = framed ? sw * FRAME.w : sw, ch = framed ? sh * FRAME.h : sh, k = Math.min(1, max / Math.max(cw, ch))
  const canvas = document.createElement('canvas'); canvas.width = Math.round(cw * k); canvas.height = Math.round(ch * k)
  const c = canvas.getContext('2d', { willReadFrequently: true })!
  c.drawImage(src, (sw - cw) / 2, (sh - ch) / 2, cw, ch, 0, 0, canvas.width, canvas.height)
  const { data, width, height } = c.getImageData(0, 0, canvas.width, canvas.height)
  return { canvas, img: { data, width, height } as Img }
}
/** The strip of the photo where the batch was read, turned level. */
function cut(photo: HTMLCanvasElement, f: Result['pack']): string {
  const s = f.spots?.[0]
  if (!s) return ''
  const [a, b, , d] = s.line.quad, wide = Math.hypot(b[0] - a[0], b[1] - a[1]), tall = Math.hypot(d[0] - a[0], d[1] - a[1]), k = Math.min(3, 640 / wide)
  const o = document.createElement('canvas'); o.width = Math.round(wide * k); o.height = Math.round(tall * k)
  const c = o.getContext('2d')!; c.scale(k, k); c.rotate(-Math.atan2(b[1] - a[1], b[0] - a[0])); c.translate(-a[0], -a[1]); c.drawImage(photo, 0, 0)
  return o.toDataURL('image/jpeg', 0.75)
}
