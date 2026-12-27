// The three answers. There is no fourth one that says a pack is fine.
import { fold, rank, size, type Pack, type Row, type Scored, type Weights } from './score.ts'
import { WEIGHTS } from './weights.ts'

export type Answer = 'MATCH' | 'NEAR' | 'NOT_LISTED' | 'UNREAD'
export type Verdict = { answer: Answer; best: Scored | null; others: Scored[] }

/** A batch code alone is never enough: other fields must agree, two of them when the code is short. */
export function mayMatch(s: Scored): boolean {
  if (s.batch !== 'exact' && s.batch !== 'lookalike') return false
  if (s.exp === 'different') return false
  const agree = [s.exp === 'same', s.maker === 'found', s.product === 'found'].filter(Boolean).length
  return agree >= (size(fold(s.row.batch)) === 'short' ? 2 : 1)
}

export function decide(pack: Pack, rows: Row[], w: Weights = WEIGHTS): Verdict {
  if (!pack.batches.some(b => fold(b).length >= 2)) return { answer: 'UNREAD', best: null, others: [] }
  const ranked = rank(pack, rows, w)
  const match = ranked.find(s => s.total >= w.match && mayMatch(s))
  if (match) return { answer: 'MATCH', best: match, others: ranked.filter(s => s !== match).slice(0, 4) }
  const best = ranked[0]
  if (best && best.total >= w.near) return { answer: 'NEAR', best, others: ranked.slice(1, 5) }
  return { answer: 'NOT_LISTED', best: null, others: ranked.slice(0, 4) }
}
