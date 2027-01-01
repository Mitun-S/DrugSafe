<script>
  import { onMount } from 'svelte'
  let { checked, check, sample } = $props()
  let aside = $state([])
  onMount(() => { if (!checked?.found) check(sample) })
  const all = $derived((checked?.found ?? []).filter((f) => f.answer === 'MATCH').slice(0, 5))
</script>

<p class="small">Demo without a server. Shop and inspector are made up. In the real system both windows are two computers, and the server passes the change on.</p>
<div class="two">
  <section><h2>The shop</h2>
    <ul>{#each all as f, i}<li><span><strong>{f.batch}</strong> {f.name}</span><button class={{ go: !aside.includes(i) }} disabled={aside.includes(i)} onclick={() => (aside = [...aside, i])}>{aside.includes(i) ? 'Set aside' : 'Set it aside'}</button></li>{/each}</ul>
  </section>
  <section class="other"><h2>The drug inspector</h2>
    <p class="count" aria-live="polite"><strong>{all.length - aside.length}</strong> of {all.length} still on the shelf</p>
    <ul>{#each all as f, i}<li class={{ off: aside.includes(i) }}><span><strong>{f.batch}</strong> {aside.includes(i) ? 'set aside by the shop' : 'still on the shelf'}</span></li>{/each}</ul>
  </section>
</div>

<style>
  .two { display: grid; grid-template-columns: 1fr 1fr; gap: 1rem; margin-top: 1rem; }
  section { padding: 1.1rem; border: 1px solid var(--edge); border-radius: 1.2rem; }
  .other { background: var(--soft); border-color: var(--soft); }
  li { display: grid; gap: 0.5rem; padding: 0.7rem 0; border-top: 1px solid var(--edge); overflow-wrap: anywhere; }
  .count { margin: 0.5rem 0; font-size: 1.2rem; }
  .count strong { font-size: 2.6rem; font-weight: 800; }
  .off { color: var(--quiet); text-decoration: line-through; }
  @media (max-width: 1000px) { .two { grid-template-columns: 1fr; } }
</style>
