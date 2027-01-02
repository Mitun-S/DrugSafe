<script>
  import all from '../../proof/results.json'
  import now from '../../proof/box.json'
  import { own } from './text.js'
  let { tongue } = $props()
  const o = (n) => own(tongue, n)
  const e = all.exam, ans = e.live.live_answers, sum = (o) => Object.values(o).reduce((a, b) => a + b, 0), pc = (x) => `${(x * 100).toFixed(1)}%`
  const wrongMatch = (ans.neighbour.MATCH ?? 0) + (ans.other.MATCH ?? 0), others = sum(ans.neighbour) + sum(ans.other)
  const first = e.reader.batch_and_expiry_in_first_picture_share, opens = all.phone.emulator.flatMap((x) => x.first_picture_ms), grew = Math.max(...all.phone.emulator.map((x) => x.memory_mb_at_the_end / x.memory_mb_after_20 - 1)), s = (x) => (x / 1000).toFixed(1)
  const rows = [
    ['Listed packs called "Not listed"', `${ans.listed.NOT_LISTED ?? 0} of ${sum(ans.listed)}`, '0', !(ans.listed.NOT_LISTED > 0)],
    ['Other packs called "Match"', `${wrongMatch} of ${others}`, '0', !wrongMatch],
    ['Listed packs answered with "Match"', `${ans.listed.MATCH} of ${sum(ans.listed)}`, '', null],
    ['Planted faults noticed by the tests', `${all.app_faults[0].noticed + all.server.planted_faults_noticed} of ${all.app_faults[0].planted + all.server.planted_faults}`, 'all', all.app_faults[0].noticed === all.app_faults[0].planted],
    ['Batch and expiry read in the very first picture', pc(first), '95%', first >= 0.95],
    ['Opening the app to the first camera picture, emulator', `${s(Math.min(...opens))} to ${s(Math.max(...opens))} s`, '1.5 s', Math.max(...opens) <= 1500],
    ['Most the memory grew in a long scan, emulator', pc(grew), '10%', grew <= 0.1],
    ['Real printed dates read without a mistake', `${pc(all.real_dates['tuned, both looks'].read_without_a_mistake)} of ${all.real_dates['tuned, both looks'].photos} photos`, '', null],
    ['Server, slowest of its load runs (95 of 100 answers)', `${Math.round(all.server.load_worst_p95_ms)} ms`, '200 ms', all.server.load_worst_p95_ms <= 200],
  ]
</script>

{#if tongue !== 'en'}<p class="small">{o('proof_english')}</p>{/if}
<h2>{o('proof_now')}</h2>
<table>
  <caption class="small">{o('proof_now_how')}</caption>
  <thead><tr><th scope="col">{o('measured')}</th><th scope="col">{o('result')}</th></tr></thead>
  <tbody>{#each now.rows as r}<tr><th scope="row">{r.mark}</th><td><strong>{r.result}</strong> {#if r.met !== null}<span class={{ missed: !r.met }}>{o(r.met ? 'met' : 'missed')}</span>{/if}</td></tr>{/each}</tbody>
</table>
<h2>{o('proof_old')}</h2>
<table>
  <caption class="small">{o('proof_old_how')}</caption>
  <thead><tr><th scope="col">{o('measured')}</th><th scope="col">{o('result')}</th><th scope="col">{o('mark')}</th></tr></thead>
  <tbody>{#each rows as [what, got, mark, met]}<tr><th scope="row">{what}</th><td><strong>{got}</strong></td><td>{mark || o('no_mark')}{#if met === false}, <strong class="missed">{o('missed')}</strong>{:else if met}, {o('met')}{/if}</td></tr>{/each}</tbody>
</table>
<h2>{o('open_title')}</h2>
<ul>{#each ['open_1', 'open_2', 'open_3'] as k}<li>{o(k)}</li>{/each}</ul>

<style>
  table { width: 100%; border-collapse: collapse; }
  caption { text-align: left; padding-bottom: 0.75rem; }
  th, td { padding: 0.7rem 0.6rem 0.7rem 0; border-top: 1px solid var(--edge); text-align: left; vertical-align: top; font-weight: 400; }
  thead th { border: 0; color: var(--quiet); font-size: 1rem; }
  td strong { font-size: 1.15rem; }
  td .missed { font-size: inherit; font-weight: 700; }
  h2 { margin: 1.75rem 0 0.6rem; }
  ul { display: grid; gap: 0.5rem; }
  /* On a narrow screen each result stands below its mark. */
  @media (max-width: 560px) { thead { position: absolute; clip-path: inset(50%); } tbody, tr, th, td { display: block; } tr { padding: 0.7rem 0; border-top: 1px solid var(--edge); } th, td { padding: 0; border: 0; } }
</style>
