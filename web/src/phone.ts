// The things a browser does by itself and an Android app must ask the phone for: save, print, speak.
import { Capacitor, registerPlugin } from '@capacitor/core'
import { Directory, Filesystem } from '@capacitor/filesystem'
import { Share } from '@capacitor/share'

export const inApp = Capacitor.isNativePlatform()
const Phone = registerPlugin<{
  speak(o: { lang: string; text: string }): Promise<{ ok: boolean }>
  print(): Promise<void>
  about(): Promise<{ model: string; android: string }>
}>('Phone')

/** Save a file. In the Android app the phone asks where it should go. */
export async function saveFile(name: string, body: Uint8Array | string, type = 'application/octet-stream') {
  const bytes = typeof body === 'string' ? new TextEncoder().encode(body) : body
  if (!inApp) {
    const a = document.createElement('a'), url = URL.createObjectURL(new Blob([bytes as BlobPart], { type }))
    a.href = url; a.download = name; a.click(); setTimeout(() => URL.revokeObjectURL(url), 5000)
    return
  }
  let s = ''
  for (let i = 0; i < bytes.length; i += 32768) s += String.fromCharCode(...bytes.subarray(i, i + 32768))
  const { uri } = await Filesystem.writeFile({ path: name, data: btoa(s), directory: Directory.Cache })
  await Share.share({ title: name, files: [uri] }).catch(() => {}) // the person closed the sheet
}
export const canShare = inApp || 'share' in navigator
export const shareText = (title: string, text: string) => (inApp ? Share.share({ title, text }) : navigator.share({ title, text })).then(() => {}, () => {})
export const printPage = () => { if (inApp) void Phone.print(); else print() }
export const phoneSpeaks = (lang: string, text: string) => Phone.speak({ lang, text }).then(r => r.ok, () => false)
export async function phoneName() {
  if (inApp) { const a = await Phone.about(); return `${a.model}, Android ${a.android}` }
  return navigator.userAgent.match(/\(([^)]+)\)/)?.[1] ?? 'browser'
}
