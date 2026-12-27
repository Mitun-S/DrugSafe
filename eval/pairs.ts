// Our answer for each labelled pair: the PDF row is read as a pack, the portal row is the only row on the list.
import { readFileSync } from 'node:fs'
import { decide } from '../web/src/core/verdict.ts'

type Side = { batch: string; exp: string; product: string; maker: string }
const pairs: { id: number; a: Side; b: Side }[] = JSON.parse(readFileSync(new URL('pairs.json', import.meta.url), 'utf8'))
console.log(JSON.stringify(Object.fromEntries(pairs.map(({ id, a, b }) => [id, decide({ batches: [a.batch], exp: a.exp, text: `${a.maker} ${a.product}` },
  [{ id: String(id), ...b, brand: '', mfg: '', reason: '', group: '', kind: 'N', months: [], lab: '' }]).answer]))))
