// The camera and pictures taken from it.
import type { Img } from './core/ocr.ts'

export const FRAME = { w: 0.92, h: 0.62 } // share of the camera picture that is read

/** Opens the back camera in this video box. Call stop when the screen closes. */
export function camera(video: HTMLVideoElement) {
  let stream: MediaStream | undefined, gone = false
  const ready = (async () => {
    if (!navigator.mediaDevices?.getUserMedia) throw new Error('no camera')
    const s = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment', width: { ideal: 1920 }, height: { ideal: 1080 } } })
    if (gone) { s.getTracks().forEach(t => t.stop()); return s }
    stream = s; video.srcObject = s
    return s
  })()
  return { ready, stop: () => { gone = true; stream?.getTracks().forEach(t => t.stop()) } }
}

/** Copy the picture, or only the guide frame of it, no longer than `max` on its long side. */
export function pixels(src: CanvasImageSource, sw: number, sh: number, max: number, framed: boolean) {
  const cw = framed ? sw * FRAME.w : sw, ch = framed ? sh * FRAME.h : sh, k = Math.min(1, max / Math.max(cw, ch))
  const canvas = document.createElement('canvas'); canvas.width = Math.round(cw * k); canvas.height = Math.round(ch * k)
  const c = canvas.getContext('2d', { willReadFrequently: true })!
  c.drawImage(src, (sw - cw) / 2, (sh - ch) / 2, cw, ch, 0, 0, canvas.width, canvas.height)
  const { data, width, height } = c.getImageData(0, 0, canvas.width, canvas.height)
  return { canvas, img: { data, width, height } as Img }
}
