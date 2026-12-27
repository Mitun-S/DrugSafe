// The three answers. There is no fourth one that says a pack is fine.
import { fold, rank, size, type Pack, type Row, type Scored, type Weights } from './score.ts'
import { margin } from './picture_check.ts'
import type { Spot } from './fields.ts'
import { WEIGHTS } from './weights.ts'

export type Answer = 'MATCH' | 'NEAR' | 'NOT_LISTED' | 'UNREAD'
/** The photo may settle a doubtful character only when the listed code is at least a fifth as likely as the guess. */
export const CLOSE = -1.6
export type Verdict = { answer: Answer; best: Scored | null; others: Scored[] }

/** A batch code alone is never enough: other fields must agree, two of them when the code is short. */
export function mayMatch(s: Scored): boolean {
  if (s.batch !== 'exact' && s.batch !== 'lookalike' && !(s.margin !== undefined && s.margin >= CLOSE)) return false
  if (s.exp === 'different') return false
  const agree = [s.exp === 'same', s.maker === 'found', s.product === 'found'].filter(Boolean).length
  return agree >= (size(fold(s.row.batch)) === 'short' ? 2 : 1)
}

export function decide(pack: Pack, rows: Row[], w: Weights = WEIGHTS, spots: Spot[] = []): Verdict {
  if (!pack.batches.some(b => fold(b))) return { answer: 'UNREAD', best: null, others: [] }
  let ranked = rank(pack, rows, w, spots.length > 0)
  if (spots.length) { // picture check on the 50 closest rows
    for (const s of ranked.slice(0, 50)) {
      if (s.batch === 'exact') continue
      const spot = spots[pack.batches.indexOf(s.read)]
      if (!spot) continue
      const level = w.batch[size(fold(s.row.batch))]
      s.margin = margin(spot, s.row.batch)
      s.total += Math.max(0, level.exact + s.margin / Math.LN2 - level[s.batch as 'lookalike'])
    }
    ranked = ranked.filter(s => s.batch !== 'one' || size(fold(s.row.batch)) !== 'short' || (s.margin ?? -99) >= CLOSE).sort((a, b) => b.total - a.total)
  }
  const match = ranked.find(s => s.total >= w.match && mayMatch(s))
  if (match) return { answer: 'MATCH', best: match, others: ranked.filter(s => s !== match).slice(0, 4) }
  // The very same code is on the list and nothing read speaks against it: always ask, whatever the points say.
  const same = ranked.find(s => s.batch === 'exact' && s.exp !== 'different')
  const best = ranked[0]?.total >= w.near ? ranked[0] : same
  if (best) return { answer: 'NEAR', best, others: ranked.filter(s => s !== best).slice(0, 4) }
  return { answer: 'NOT_LISTED', best: null, others: ranked.slice(0, 4) }
}
