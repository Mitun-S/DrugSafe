// Signed list files: check the signature first, then merge the monthly update into the base.
import { verifyAsync } from '@noble/ed25519'
import { PUBLIC_KEY } from './key.ts'
import type { Row } from './score.ts'

export type ListFile = { v: 1; month: string; cols: string[]; missing: Record<string, string[]>; rows: unknown[][] }
export type FileInfo = { file: string; sha256: string; sig: string; month: string; rows: number }
export type Manifest = { v: 1; files: FileInfo[] }
export type Ledger = { month: string; rows: Row[]; missing: string[] }

const bytes = (hex: string) => Uint8Array.from(hex.match(/../g) ?? [], h => parseInt(h, 16))

/** Throws when even one byte was changed. */
export async function open<T = ListFile>(raw: Uint8Array, sig: string, key = PUBLIC_KEY): Promise<T> {
  const good = await verifyAsync(bytes(sig), raw, bytes(key)).catch(() => false)
  if (!good) throw new Error('BAD_SIGNATURE')
  return JSON.parse(new TextDecoder().decode(raw))
}

export function merge(files: ListFile[]): Ledger {
  const all = new Map<string, Row>()
  const sorted = [...files].sort((a, b) => a.month.localeCompare(b.month))
  for (const f of sorted) for (const r of f.rows) {
    const row = Object.fromEntries(f.cols.map((c, i) => [c, r[i]])) as unknown as Row
    const old = all.get(row.id)
    all.set(row.id, old ? { ...old, kind: row.kind === 'S' ? 'S' : old.kind, months: [...new Set([...old.months, ...row.months])] } : row)
  }
  const last = sorted.at(-1)
  return { month: last?.month ?? '', rows: [...all.values()], missing: last?.missing[last.month] ?? [] }
}
