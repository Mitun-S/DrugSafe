// Batch and expiry from the code printed on a pack. Only two things are believed: the GS1 rules, where each part
// has a number that says what it is, and text with a clear "Batch No:" label, which the person must confirm.
import { month } from './stock.ts'

export type Scanned = { format: string; text: string; bytes: Uint8Array; gs1: boolean }
export type PackCode =
  | { kind: 'gs1'; batch: string; exp: string; gtin: string }
  | { kind: 'text'; text: string; batch: string; exp: string }

const FIXED: Record<string, number> = { '00': 18, '01': 14, '02': 14, '03': 14, '04': 16, 11: 6, 12: 6, 13: 6, 15: 6, 16: 6, 17: 6, 18: 6, 19: 6, 20: 2, 41: 13 }
/** How many digits the part's number has. */
const digits = (p: string) => (/^(0[0-4]|1\d|2[0-2]|30|37|9\d)/.test(p) ? 2 : /^(2[3-5]|4[0-2])/.test(p) ? 3 : /^(3[1-69]|43|7[0-2]|8[0-2])/.test(p) ? 4 : 0)

/** The last digit of a product number is a check on the others. */
export function goodGtin(g: string): boolean {
  return /^\d{14}$/.test(g) && [...g].reduce((t, c, i) => t + +c * (i % 2 ? 1 : 3), 0) % 10 === 0
}
const expiry = (s = '') => (/^\d\d(0[1-9]|1[0-2])([0-2]\d|3[01])$/.test(s) ? `20${s.slice(0, 2)}-${s.slice(2, 4)}` : '')
function made(p: Record<string, string>): PackCode | null {
  if (!goodGtin(p['01'] ?? p['02'] ?? '') || !/^[!-~]{1,20}$/.test(p['10'] ?? '')) return null
  return { kind: 'gs1', batch: p['10'].toUpperCase(), exp: expiry(p['17']), gtin: p['01'] ?? p['02'] }
}
/** The parts of a GS1 code. Null when any part breaks the rules: then nothing in it is believed. */
export function parts(s: string): Record<string, string> | null {
  const out: Record<string, string> = {}
  while (s) {
    if (s[0] === '\x1d') { s = s.slice(1); continue }
    const n = digits(s), key = s.slice(0, n)
    if (!n || !/^\d+$/.test(key)) return null
    const size = FIXED[key.slice(0, 2)] ?? (/^3[1-6]/.test(key) ? 6 : 0), end = size ? n + size : (s.indexOf('\x1d') + 1 || s.length + 1) - 1
    const value = s.slice(n, end)
    if (!value || (size && !new RegExp(`^\\d{${size}}$`).test(value)) || (key in out && out[key] !== value)) return null
    out[key] = value; s = s.slice(end)
  }
  return out
}
function printed(s: string) { // the same parts written with brackets, as some makers put in a plain QR
  if (!/^\(0[12]\)/.test(s)) return null
  return Object.fromEntries([...s.matchAll(/\((\d{2,4})\)([^(]+)/g)].map(m => [m[1], m[2].trim()]))
}
function link(s: string) { // a GS1 web link: https://any.name/01/(product)/10/(batch)?17=(expiry)
  if (!/^https?:\/\//i.test(s) || !/\/01\/\d{14}(\/|\?|$)/.test(s)) return null
  try {
    const u = new URL(s), p = u.pathname.split('/').map(decodeURIComponent), at = p.indexOf('01'), out: Record<string, string> = Object.fromEntries(u.searchParams)
    for (let i = at; i + 1 < p.length; i += 2) out[p[i]] = p[i + 1]
    return out
  } catch { return null }
}
export function packCode(c: Scanned): PackCode {
  const p = c.gs1 ? parts(String.fromCharCode(...c.bytes)) : printed(c.text) ?? link(c.text), g = p && made(p)
  if (g) return g
  const text = c.text.replace(/[^\P{C}\n]/gu, ' ').trim().slice(0, 600)
  const b = /\b(?:BATCH|LOT|B)\s*\.?\s*(?:NO|NUMBER|CODE)?\s*[.:=#]+\s*([A-Z0-9][A-Z0-9\-/]{1,19})(?![A-Z0-9])/i.exec(text)
  const e = /\bEXP(?:IRY)?\.?\s*(?:DATE|DT)?\s*[.:=]+\s*([A-Z0-9][A-Z0-9\-/. ]{3,11})/i.exec(text)
  return { kind: 'text', text, batch: b && /\d/.test(b[1]) ? b[1].toUpperCase() : '', exp: e ? month(e[1].trim()) || '' : '' }
}
