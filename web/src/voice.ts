// Recorded clip when we have one, else the phone's own voice.
import { inApp, phoneSpeaks } from './phone.ts'
import type { Lang } from './i18n.ts'
let clips: Record<string, string[]> = {}
fetch(new URL('audio/clips.json', document.baseURI)).then(r => r.json()).then(c => { clips = c }, () => {})
let playing: HTMLAudioElement | null = null
/** Resolves false when the phone cannot speak this language. */
export async function speak(lang: Lang, key: string, text: string): Promise<boolean> {
  playing?.pause()
  if (clips[lang]?.includes(key)) { playing = new Audio(new URL(`audio/${lang}/${key}.mp3`, document.baseURI).href); return playing.play().then(() => true, () => false) }
  if (inApp) return phoneSpeaks(lang, text)
  if (!('speechSynthesis' in window)) return false
  speechSynthesis.cancel()
  let all = speechSynthesis.getVoices()
  if (!all.length) { await new Promise(r => { speechSynthesis.onvoiceschanged = r; setTimeout(r, 800) }); all = speechSynthesis.getVoices() }
  const v = all.find(v => v.lang.replace('_', '-').toLowerCase() === `${lang}-in`) ?? all.find(v => v.lang.toLowerCase().startsWith(lang))
  if (!v) return false
  const u = new SpeechSynthesisUtterance(text); u.voice = v; u.lang = v.lang; u.rate = 0.95
  speechSynthesis.speak(u)
  return true
}
