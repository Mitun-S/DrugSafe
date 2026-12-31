// The next best look. When the answer is "near", which missing fact would settle it?
import type { Scored, Weights } from './score.ts'
import { judge, type Verdict } from './verdict.ts'
import { WEIGHTS } from './weights.ts'

export type Ask = 'expiry' | 'name' | 'maker' | 'closer'
/** The one thing to show the camera next, or null when nothing could change the answer. */
export function nextLook(v: Verdict, w: Weights = WEIGHTS): Ask | null {
  const s = v.best
  if (v.answer !== 'NEAR' || !s) return null
  const now = judge(s, w)
  /** The answer if this field agreed, and if it did not. */
  const try_ = (field: 'exp' | 'maker' | 'product', yes: Partial<Scored>, no: Partial<Scored>, up: number, down: number) => {
    const to = (x: Partial<Scored>, p: number) => judge({ ...s, ...x, points: { ...s.points, [field]: p }, total: s.total - s.points[field] + p }, w)
    return { changes: +(to(yes, up) !== now) + +(to(no, down) !== now), swing: up - down }
  }
  const asks: { ask: Ask; changes: number; swing: number }[] = []
  if (s.exp === 'missing' && s.row.exp) asks.push({ ask: 'expiry', ...try_('exp', { exp: 'same' }, { exp: 'different' }, w.exp.same, w.exp.different) })
  if (s.product !== 'found') asks.push({ ask: 'name', ...try_('product', { product: 'found' }, { product: 'not_found' }, w.product.found, w.product.not_found) })
  if (s.maker !== 'found') asks.push({ ask: 'maker', ...try_('maker', { maker: 'found' }, { maker: 'not_found' }, w.maker.found, w.maker.not_found) })
  const best = asks.filter(a => a.changes).sort((a, b) => b.changes - a.changes || b.swing - a.swing)[0]
  if (best) return best.ask
  return s.batch !== 'exact' ? 'closer' : null // only the letters of the batch are in doubt
}
