<script>
  import { onMount } from 'svelte'
  import { own } from './text.js'
  let { checked, check, sample, tongue } = $props()
  const o = (n, ...p) => own(tongue, n, ...p)
  let aside = $state([])
  onMount(() => { if (!checked?.found) check(sample) })
  const all = $derived((checked?.found ?? []).filter((f) => f.answer === 'MATCH').slice(0, 5))
</script>

<p class="small">{o('aside_made')}</p>
<div class="two">
  <section><h2>{o('aside_shop')}</h2>
    <ul>{#each all as f, i}<li><span><strong>{f.batch}</strong> {f.name}</span><button class={{ go: !aside.includes(i) }} disabled={aside.includes(i)} onclick={() => (aside = [...aside, i])}>{o(aside.includes(i) ? 'aside_done' : 'aside_do')}</button></li>{/each}</ul>
  </section>
  <section class="other"><h2>{o('aside_inspector')}</h2>
    <p class="count" aria-live="polite">{o('aside_left', all.length - aside.length, all.length)}</p>
    <ul>{#each all as f, i}<li class={{ off: aside.includes(i) }}><span><strong>{f.batch}</strong> {o(aside.includes(i) ? 'aside_off' : 'aside_on')}</span></li>{/each}</ul>
  </section>
</div>

<style>
  .two { display: grid; grid-template-columns: 1fr 1fr; gap: 1rem; margin-top: 1rem; }
  section { padding: 1.1rem; border: 1px solid var(--edge); border-radius: 1.2rem; }
  .other { background: var(--soft); border-color: var(--soft); }
  li { display: grid; gap: 0.5rem; padding: 0.7rem 0; border-top: 1px solid var(--edge); overflow-wrap: anywhere; }
  .count { margin: 0.5rem 0; font-size: 1.7rem; line-height: 1.15; font-weight: 800; }
  .off { color: var(--quiet); text-decoration: line-through; }
  @media (max-width: 1000px) { .two { grid-template-columns: 1fr; } }
</style>
