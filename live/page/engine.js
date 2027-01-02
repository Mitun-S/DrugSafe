// The page's side of the worker.
const worker = new Worker(new URL('./worker.js', import.meta.url), { type: 'module' })
const waiting = new Map(); let last = 0; let onPart = () => {}
worker.onmessage = ({ data: m }) => {
  if (m.part) return onPart(m.part / m.parts)
  const w = waiting.get(m.id)
  waiting.delete(m.id); m.error ? w?.no(new Error(m.error)) : w?.yes(m.answer)
}
worker.onerror = (e) => { for (const w of waiting.values()) w.no(new Error(e.message || 'The reader stopped')); waiting.clear() }
const ask = (name, all = [], move = []) => new Promise((yes, no) => { const id = ++last; waiting.set(id, { yes, no }); worker.postMessage({ id, ask: name, with: all }, move) })

export const open = (part) => { onPart = part; return ask('open', [new URL('./', location.href).href]) }
export const look = (image) => ask('look', [image], [image.data.buffer])
export const more = () => ask('more')
export const hold = () => ask('hold', [today()])
export const edit = (id, name, batch, exp, parts) => ask('edit', [id, name, batch, exp, parts])
export const photo = (image) => ask('photo', [image], [image.data.buffer])
export const next = () => ask('next')
export const typed = (batch, name, exp) => ask('typed', [batch, name, exp])
export const find = (text) => ask('find', [text])
export const stock = (file) => ask('stock', [file, today()])
const today = () => new Date().toLocaleDateString('sv') // 2027-01-02, where the person is
export const start = (old) => ask('start', [today(), old])
export const ready = () => ask('ready')
export const drop = (id) => ask('drop', [id])
export const box = (old, child) => ask('box', [today(), old, child])
export const card = () => ask('card', [today()])
export const forShop = (id) => ask('forShop', [id])
export const bill = (image) => ask('bill', [image], [image.data.buffer])
export const keep = (chosen) => ask('keep', [chosen, today()])
/** A prescription: where its lines are, names by their first letters, and what to ask about the lines a person wrote. */
export const sheet = (image) => ask('sheet', [image], [image.data.buffer])
export const names = (typed) => ask('names', [typed])
export const asks = (lines) => ask('asks', [lines, today()])
export const care = (id, taken = '') => ask('care', [id, taken])

/** Anything that can be drawn, as dots. Not larger than a camera picture of the app. */
export function dots(from, w, h, most = 1280) {
  const k = Math.min(1, most / Math.max(w, h)); const c = new OffscreenCanvas(Math.round(w * k), Math.round(h * k)); const x = c.getContext('2d', { willReadFrequently: true })
  x.drawImage(from, 0, 0, c.width, c.height); return x.getImageData(0, 0, c.width, c.height)
}
