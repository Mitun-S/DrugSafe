// The app's own words in its three languages, so that page and app never say different things.
import en from '../../app/src/main/res/values/strings.xml?raw'
import hi from '../../app/src/main/res/values-hi/strings.xml?raw'
import ta from '../../app/src/main/res/values-ta/strings.xml?raw'

const read = (xml) => Object.fromEntries([...new DOMParser().parseFromString(xml, 'text/xml').querySelectorAll('resources > string')].map((s) => [s.getAttribute('name'), s.textContent.replace(/\\(['"n])/g, (_, c) => (c === 'n' ? '\n' : c))]))
const many = (xml) => Object.fromEntries([...new DOMParser().parseFromString(xml, 'text/xml').querySelectorAll('plurals')].map((p) => [p.getAttribute('name'), Object.fromEntries([...p.children].map((i) => [i.getAttribute('quantity'), i.textContent]))]))
const counts = { en: many(en), ta: many(ta), hi: many(hi) }
const all = { en: read(en), ta: read(ta), hi: read(hi) }
export const tongues = { en: 'English', ta: 'தமிழ்', hi: 'हिन्दी' }
export const word = (tongue, name, ...put) => (all[tongue][name] ?? all.en[name] ?? name).replace(/%(\d)\$[sd]/g, (_, n) => put[n - 1] ?? '')
/** The same, where the words change with the number. */
export const counted = (tongue, name, n, ...put) => counts[tongue][name][n === 1 ? 'one' : 'other'].replace(/%(\d)\$[sd]/g, (_, i) => [n, ...put][i - 1] ?? '')
/** 2027-04 as April 2027. */
export const month = (ym, tongue = 'en') => (/^\d{4}-\d\d$/.test(ym ?? '') ? new Intl.DateTimeFormat(`${tongue}-IN`, { month: 'long', year: 'numeric', timeZone: 'UTC' }).format(new Date(`${ym}-01T00:00:00Z`)) : (ym ?? ''))
const hints = { LIGHT: 'hint_light', GLARE: 'hint_glare', STILL: 'hint_still', CLOSER: 'hint_closer', TURN: 'hint_turn', FLAP: 'hint_flap', AGAIN: 'hint_again', CLASH: 'hint_clash', MEDICINE: 'hint_medicine', NAME: 'near_name' }
export const hint = (h) => hints[h] ?? 'hint_batch'
const asks = { EXPIRY: 'near_expiry', NAME: 'near_name', MAKER: 'near_maker', CLOSER: 'near_do' }
/** The words for the one fact that is missing. */
export const ask = (a) => asks[a] ?? 'near_do'
export const answer = { MATCH: 'match', NEAR: 'near', NOT_LISTED: 'not_listed' }
/** What to do now, in one line. */
export const todo = (tongue, said, upTo) => said.answer === 'MATCH' ? word(tongue, 'match_do') : said.answer === 'NEAR' ? word(tongue, 'near_tell') : word(tongue, 'not_listed_do', month(upTo, tongue))
/** The short name, as the app shows it. */
export const short = (r) => r.brand || r.product.split('(')[0].trim() || r.product
export const expired = (ym) => ym && ym < new Date().toISOString().slice(0, 7)
/** One warning of the box in words. The same warning about several other packs is one sentence. */
export const warn = (tongue, group) => {
  const w = group[0], t = (n, ...p) => word(tongue, n, ...p), others = [...new Set(group.map((x) => x.other).filter(Boolean))].join('; '), what = w.word[tongue] || w.what
  switch (w.danger) {
    case 'FAILED': return t('w_failed', month(w.row.month, tongue))
    case 'UNSURE': return t('w_unsure')
    case 'EXPIRED': return t('expired')
    case 'SOON': return t('soon')
    case 'BANNED': return t('w_banned', w.what.split(', ')[0])
    case 'CHILD': return t(w.strict ? 'w_child' : 'w_child_ask', w.age)
    case 'PAIR': return t('w_pair', others)
    default: return t('w_twice', what[0].toUpperCase() + what.slice(1), others)
  }
}
