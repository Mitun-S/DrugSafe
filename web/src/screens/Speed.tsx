import { useEffect, useRef, useState } from 'react'
import { decide } from '../core/verdict.ts'
import type { Ledger } from '../core/pack.ts'
import { phoneName, saveFile } from '../phone.ts'
import { prepare, readPhoto } from '../reader.ts'
import { camera, pixels } from '../eye.ts'

const READS = 30
type Done = { phone: string; at: string; reads: number; median_s: number; slowest_5pct_s: number; seconds: number[]; batches: string[] }
/** Times the whole way from a camera picture to an answer, 30 times, on this phone. Opened with #speed. */
export function Speed({ ledger }: { ledger: Ledger }) {
  const video = useRef<HTMLVideoElement>(null), [n, setN] = useState(-1), [done, setDone] = useState<Done | null>(null), [bad, setBad] = useState('')
  useEffect(() => { const c = camera(video.current!); c.ready.catch(e => setBad(String(e))); return c.stop }, [])
  async function go() {
    try {
      setDone(null); setN(0); await prepare()
      const v = video.current!, seconds: number[] = [], batches: string[] = []
      for (let i = 0; i <= READS; i++) { // the first read warms up and is not counted
        const t = performance.now(), f = await readPhoto(pixels(v, v.videoWidth, v.videoHeight, 1280, true).img)
        decide(f, ledger.rows, undefined, f.spots)
        if (i) { seconds.push((performance.now() - t) / 1000); batches.push(f.batches[0] ?? '') }
        setN(i)
      }
      const s = [...seconds].sort((a, b) => a - b), at = (q: number) => +s[Math.ceil(q * s.length) - 1].toFixed(2)
      setDone({ phone: await phoneName(), at: new Date().toISOString(), reads: READS, median_s: at(0.5), slowest_5pct_s: at(0.95), seconds: seconds.map(x => +x.toFixed(3)), batches })
    } catch (e) { setBad(String(e)) }
    setN(-1)
  }
  return <section className="scan"><h1>Speed test</h1><p>Point at a pack, hold still and start. {READS} reads, from camera picture to answer.</p>
    <div className="eye on"><video ref={video} autoPlay playsInline muted /><div className="frame" /></div>
    <p className="tip" role="status">{bad || (n >= 0 ? `Read ${n} of ${READS}` : done ? `${done.phone}. Median ${done.median_s} s, slowest one in twenty ${done.slowest_5pct_s} s. Last batch read: ${done.batches.at(-1) || 'none'}` : 'Ready')}</p>
    <div className="row"><button className="main" disabled={n >= 0} onClick={go}>Start</button>{done && <button onClick={() => saveFile('speed.json', JSON.stringify(done), 'application/json')}>Save the result</button>}</div>
  </section>
}
