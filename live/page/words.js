// The app's own words in its three languages, so that page and app never say different things.
import en from '../../app/src/main/res/values/strings.xml?raw'
import hi from '../../app/src/main/res/values-hi/strings.xml?raw'
import ta from '../../app/src/main/res/values-ta/strings.xml?raw'

const read = (xml) => Object.fromEntries([...new DOMParser().parseFromString(xml, 'text/xml').querySelectorAll('resources > string')].map((s) => [s.getAttribute('name'), s.textContent.replace(/\\(['"n])/g, (_, c) => (c === 'n' ? '\n' : c))]))
const all = { en: read(en), ta: read(ta), hi: read(hi) }
export const tongues = { en: 'English', ta: 'தமிழ்', hi: 'हिन्दी' }
export const word = (tongue, name, ...put) => (all[tongue][name] ?? all.en[name] ?? name).replace(/%(\d)\$[sd]/g, (_, n) => put[n - 1] ?? '')
/** 2027-04 as April 2027. */
export const month = (ym, tongue = 'en') => (/^\d{4}-\d\d$/.test(ym ?? '') ? new Intl.DateTimeFormat(`${tongue}-IN`, { month: 'long', year: 'numeric', timeZone: 'UTC' }).format(new Date(`${ym}-01T00:00:00Z`)) : (ym ?? ''))
const hints = { LIGHT: 'hint_light', GLARE: 'hint_glare', STILL: 'hint_still', CLOSER: 'hint_closer', TURN: 'hint_turn', FLAP: 'hint_flap', AGAIN: 'hint_again', CLASH: 'hint_clash', MEDICINE: 'hint_medicine', NAME: 'near_name' }
export const hint = (h) => hints[h] ?? 'hint_batch'
const asks = { EXPIRY: 'near_expiry', NAME: 'near_name', MAKER: 'near_maker' }
export const answer = { MATCH: 'match', NEAR: 'near', NOT_LISTED: 'not_listed' }
/** What to do now, in one line. */
export const todo = (tongue, said, upTo) => said.answer === 'MATCH' ? word(tongue, 'match_do') : said.answer === 'NEAR' ? word(tongue, asks[said.ask] ?? 'near_do') : word(tongue, 'not_listed_do', month(upTo, tongue))
/** The short name, as the app shows it. */
export const short = (r) => r.brand || r.product.split('(')[0].trim() || r.product
export const expired = (ym) => ym && ym < new Date().toISOString().slice(0, 7)
