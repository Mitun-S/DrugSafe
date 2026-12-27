// Medicine combinations named in official ban notices since 2023 (Section 26A).
// Only the same set of ingredients counts, in the same form and strength when the notice names them.
import { edits } from './score.ts'
import { plain } from './salts.ts'

export type Ban = { id: string; text: string; notice: string; date: string; kind: 'banned' | 'restricted' }
export type BanFile = { v: 1; source: string; files: Record<string, string>; rows: Ban[] }

const SALT = new Set(('hydrochloride hydrobromide maleate sulphate sulfate citrate sodium potassium phosphate nitrate mononitrate acetate gluconate tartrate bitartrate mesylate besylate succinate fumarate ' +
  'trihydrate dihydrate monohydrate anhydrous hydrate magnesium calcium stearate dipropionate valerate tromethamine dihydrochloride chloride ip bp usp eq to elemental acid extract dried').split(' '))
const NOISE = new Set(('tablet tablets capsule capsules injection syrup suspension solution oral liquid cream ointment gel lotion soap spray topical eye ear nasal drops drop infusion hard gelatin soft dispersible dt film coated enteric as ' +
  'sustained release prolonged extended modified sr er xr mr cr mg mcg gm ml iu per of the for combikit kit paediatric pediatric junior forte plus or w v').split(' '))
const FORMS: [string, RegExp][] = [['dispersible', /dispersible|\bdt\b/], ['injection', /\binj|infusion|\bvial|\bamp/], ['liquid', /syrup|\bsyp|\bsyr\b|susp|oral liquid|oral sol|\bdrops?\b/], ['solid', /tab|cap(?!s?aicin)/], ['skin', /cream|gel\b(?!atin)|ointment|\boint|lotion|soap\b(?! noodles)|spray|topical/], ['eye', /\beye\b/]]

/** 'Cetirizine HCl IP 5mg + PCM Tab' becomes ['cetirizine', 'paracetamol']. */
export function ingredients(name: string): string[] {
  const parts = name.toLowerCase().replace(/\([^)]*\)?/g, ' ').replace(/\b(?:with|and)\b/g, '+').replace(/(\d)\s*\/\s*(\d)/g, '$1 $2').split(/[+&,/]/)
  const out = parts.map(p => {
    const all = plain(p).filter(w => w && !NOISE.has(w)), core = all.filter(w => !SALT.has(w))
    return (core.length ? core : all).join(' ')
  }).filter(p => p.length > 2)
  return [...new Set(out)]
}
const forms = (s: string) => FORMS.filter(([, re]) => re.test(s.toLowerCase())).map(([f]) => f)
const strengths = (s: string) => [...s.toLowerCase().matchAll(/(\d+(?:\.\d+)?)(?=(?:\s*\/\s*\d+(?:\.\d+)?)*\s*(?:mg|mcg|gm|g|%))/g)].map(m => +m[1])
/** One wrong letter in a long name is a misspelling. Two can be another medicine: ampicillin, amoxicillin. */
const same = (a: string, b: string) => a === b || (Math.min(a.length, b.length) >= 7 && edits(a, b) === 1)

type Ready = { ban: Ban; names: string[]; forms: string[]; strengths: number[] }
const cache = new WeakMap<Ban[], Ready[]>()
export function findBan(name: string, bans: Ban[]): Ban | null {
  const names = ingredients(name)
  if (names.length < 2) return null
  let ready = cache.get(bans)
  if (!ready) cache.set(bans, (ready = bans.map(ban => ({ ban, names: ingredients(ban.text), forms: forms(ban.text), strengths: strengths(ban.text) }))))
  const f = forms(name), mg = strengths(name)
  const hit = (like: (a: string, b: string) => boolean) => ready.find(r => {
    if (r.names.length !== names.length || !r.names.every(x => names.some(n => like(x, n)))) return false
    if (r.forms.includes('dispersible') ? !f.includes('dispersible') : r.forms.length && f.length && !r.forms.some(x => f.includes(x))) return false
    return !r.strengths.length || (mg.length >= names.length && mg.every(n => r.strengths.includes(n)))
  })?.ban
  return hit((a, b) => a === b) ?? hit(same) ?? null
}
