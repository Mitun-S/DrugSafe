// Reads aloud, only with a voice that is stored in this device, so the words never go through the internet.
import { tongues } from './words.js'
const voices = () => globalThis.speechSynthesis?.getVoices().filter((v) => v.localService) ?? []
export const can = (tongue) => tongue in tongues && voices().some((v) => v.lang.toLowerCase().startsWith(tongue))
/** Calls back whenever the browser has found its voices. */
export function heard(tell) { const s = globalThis.speechSynthesis; if (!s) return () => {}; s.addEventListener?.('voiceschanged', tell); return () => s.removeEventListener?.('voiceschanged', tell) }
export function speak(tongue, text) {
  const all = voices().filter((v) => v.lang.toLowerCase().startsWith(tongue)), voice = all.find((v) => /in$/i.test(v.lang)) ?? all[0]
  if (!voice) return
  const u = new SpeechSynthesisUtterance(text); u.voice = voice; u.lang = voice.lang; speechSynthesis.cancel(); speechSynthesis.speak(u)
}
