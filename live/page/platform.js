// What the app's shared code asks of the page: text files that came with it, and the check of a seal.
import { ed25519 } from '@noble/curves/ed25519.js'

const files = {}
export const bring = (name, text) => { files[name] = text }
export const textFile = (name) => files[name] ?? (() => { throw new Error(`${name} did not come with the page`) })()

const bytes = (a) => new Uint8Array(a.buffer, a.byteOffset, a.byteLength)
export const sealIsRight = (seal, file, key) => ed25519.verify(bytes(seal), bytes(file), bytes(key), { zip215: false })
