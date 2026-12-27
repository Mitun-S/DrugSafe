// Pick the batch, expiry and dates out of the lines read from a pack.
import type { Line } from './ocr.ts'
import type { Pack } from './score.ts'

/** Where on the photo a batch was read, so the picture check can look again. */
export type Spot = { line: Line; from: number; to: number }
export type Fields = Pack & { mfg: string; spots: Spot[]; labelled: boolean; boxes?: Line['quad'][]; size?: [number, number] }

const MON = 'JAN FEB MAR APR MAY JUN JUL AUG SEP OCT NOV DEC'.split(' ')
const DATE = /(?:\b|^|[^A-Z])((JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC)[A-Z]{0,6}[\s.,\-/']{0,3}(20[0-4]\d|[0-4]\d)|(?:[0-3]?\d[/\-.])?(0?[1-9]|1[0-2])\s?[/\-.]\s?(20[0-4]\d|[0-4]\d))(?!\d)/g
const BATCH = /(?:\bB(?:ATCH)?[.,:\s]*N[O0Q][.,:;\s]*|\bBATCH(?:\s*(?:NUMBER|CODE))?|\bLOT(?:\s*N[O0])?|\bB[./]?N(?=[.:\s]))[\s.:;,\-]*/
const EXP = /E[XK]P(?:IRY)?|USE\s*BEFORE|BEST\s*BEFORE/
const MFG = /MF[GD]|M[FA]NU?F|\bMFD|PKD|DOM\b/
const STOP = /^(?:MFG|MFD|MFR|EXP|EXPIRY|MRP|M\.?R\.?P|RS|DATE|NO|INCL|PRICE|LIC|PKD)/

function dates(text: string) {
  const out: { at: number; ym: string }[] = []
  for (const m of text.matchAll(DATE)) {
    const y = +(m[3] ?? m[5]), mo = m[2] ? MON.indexOf(m[2]) + 1 : +m[4]
    const ym = `${y < 100 ? 2000 + y : y}-${String(mo).padStart(2, '0')}`
    if (ym >= '2015' && ym < '2036') out.push({ at: m.index + m[0].indexOf(m[1]), ym })
  }
  return out
}

/** The first token after `at` that could be a batch code. */
function token(line: Line, at: number): Spot & { code: string } | null {
  const up = line.text.toUpperCase()
  let i = at
  while (i < up.length && !/[A-Z0-9]/.test(up[i])) i++
  let j = i
  while (j < up.length && /[A-Z0-9\-/.]/.test(up[j])) j++
  // a code printed with one space inside, "ABT 24001"
  if (/^[A-Z]{1,4}$/.test(up.slice(i, j)) && /^\s\d{3,}/.test(up.slice(j)) && !STOP.test(up.slice(i))) { j++; while (j < up.length && /[A-Z0-9\-/]/.test(up[j])) j++ }
  // spaces around a dash, "PAK -515"
  const more = /^(\s*[-/]\s*|(?<=[-/])\s+)([A-Z0-9][A-Z0-9\-/]*)/.exec(up.slice(j)) ?? (/[-/]$/.test(up.slice(i, j)) ? /^(\s+)([A-Z0-9][A-Z0-9\-/]*)/.exec(up.slice(j)) : null)
  if (more && /\d/.test(more[2]) && !STOP.test(more[2])) j += more[0].length
  let code = up.slice(i, j).replace(/[.\-/\s]+$/, '').replace(/\s*([-/])\s*/g, '$1')
  const glued = code.search(/(?<=\d)(?:MFG|MFD|EXP|MRP)/)
  if (glued > 0) code = code.slice(0, glued)
  if (code.replace(/[^A-Z0-9]/g, '').length < 2 || STOP.test(code) || !/\d/.test(code)) return null
  return { line, from: i, to: Math.min(j, line.letters.length) - 1, code }
}

const mid = (l: Line) => ({ x: (l.quad[0][0] + l.quad[2][0]) / 2, y: (l.quad[0][1] + l.quad[2][1]) / 2, h: Math.hypot(l.quad[3][0] - l.quad[0][0], l.quad[3][1] - l.quad[0][1]) })

/** Lines to the right of a label on the same height, then the ones just below it. */
function beside(label: Line, lines: Line[]) {
  const a = mid(label)
  return lines.filter(l => l !== label).map(l => ({ l, m: mid(l) }))
    .filter(({ m }) => (Math.abs(m.y - a.y) < a.h * 0.7 && m.x > a.x) || (m.y > a.y && m.y - a.y < a.h * 2.2 && Math.abs(m.x - a.x) < a.h * 5))
    .sort((p, q) => Math.hypot((p.m.x - a.x) / 3, (p.m.y - a.y) * 1.5) - Math.hypot((q.m.x - a.x) / 3, (q.m.y - a.y) * 1.5)).map(({ l }) => l)
}

/** A label and everything printed to its right on the same height, joined: print often breaks into pieces. */
function row(label: Line, lines: Line[]) {
  const a = mid(label)
  return [label, ...lines.filter(l => l !== label && Math.abs(mid(l).y - a.y) < a.h * 0.6 && mid(l).x > a.x)].sort((p, q) => mid(p).x - mid(q).x).map(l => l.text).join(' ').toUpperCase()
}

export function pickFields(lines: Line[]): Fields {
  const found: (Spot & { code: string })[] = []
  let exp = '', mfg = ''
  const all: string[] = []
  for (const line of lines) {
    const up = line.text.toUpperCase()
    const b = BATCH.exec(up)
    if (b) {
      const t = token(line, b.index + b[0].length) ?? beside(line, lines).filter(l => !dates(l.text.toUpperCase()).length).map(l => token(l, 0)).find(Boolean)
      if (t && !found.some(f => f.code === t.code)) found.push(t)
    }
    const ds = dates(up), e = EXP.exec(up), m = MFG.exec(up)
    all.push(...ds.map(d => d.ym))
    if (e && !exp) exp = (ds.find(d => d.at > e.index) ?? { ym: '' }).ym || beside(line, lines).slice(0, 2).map(l => dates(l.text.toUpperCase()).at(-1)?.ym).find(Boolean) || dates(row(line, lines)).at(-1)?.ym || ''
    if (m && !mfg) mfg = (ds.find(d => d.at > m.index) ?? { ym: '' }).ym
  }
  const labelled = found.length > 0
  if (!labelled) for (const line of lines) { // no label seen: try every code-like word that is not a date or a price
    const up = line.text.toUpperCase()
    if (/MRP|M\.R\.P|RS\.?\s*\d|LIC|₹|TAX/.test(up)) continue
    const ds = dates(up)
    for (const w of up.matchAll(/[A-Z0-9][A-Z0-9\-/]{3,14}/g)) {
      if (!/\d.*\d/.test(w[0]) || /^(19|20)\d\d$/.test(w[0]) || /^\d*(MG|ML|MCG|GM|IU)$/.test(w[0]) || ds.some(d => d.at >= w.index - 2 && d.at <= w.index + w[0].length)) continue
      if (found.length < 6) found.push({ line, from: w.index, to: w.index + w[0].length - 1, code: w[0] })
    }
  }
  const later = [...new Set(all)].sort()
  if (!exp && later.length > 1) exp = later.at(-1)!
  if (exp && exp === mfg && later.at(-1)! > exp) exp = later.at(-1)!
  return { batches: found.map(f => f.code), exp, mfg, text: lines.map(l => l.text).join(' '), spots: found.map(({ line, from, to }) => ({ line, from, to })), labelled }
}
