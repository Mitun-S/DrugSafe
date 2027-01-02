<script>
  import { answer, ask, expired, month, short, todo, word } from './words.js'
  import Listen from './Listen.svelte'
  let { said, upTo, tongue = 'en', next, took, keep, more } = $props()
  const t = (n, ...p) => word(tongue, n, ...p)
  const row = $derived(said.row)
  /** The pack's letters above the list's. A letter that differs changes places with its ground. */
  const pairs = $derived.by(() => {
    const a = [...said.batch], b = [...(row?.batch ?? '')]; const same = (x, y) => x?.toUpperCase() === y?.toUpperCase()
    const d = Array.from({ length: a.length + 1 }, (_, i) => Array.from({ length: b.length + 1 }, (_, j) => (i && j ? 0 : i + j)))
    for (let i = 1; i <= a.length; i++) for (let j = 1; j <= b.length; j++) d[i][j] = Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + (same(a[i - 1], b[j - 1]) ? 0 : 1))
    const out = []; let i = a.length, j = b.length
    while (i || j) { const go = i && j && d[i][j] === d[i - 1][j - 1] + (same(a[i - 1], b[j - 1]) ? 0 : 1); if (go) out.unshift([a[--i], b[--j]]); else if (i && d[i][j] === d[i - 1][j] + 1) out.unshift([a[--i], '']); else out.unshift(['', b[--j]]) }
    return out.map(([x, y]) => ({ x, y, off: !!row && !same(x, y) }))
  })
</script>

<section class="answer {said.answer}" aria-live="assertive" data-answer={said.answer}>
  <div class="head">
    <h2>{t(answer[said.answer])}</h2>
    <div class="todo"><p>{todo(tongue, said, upTo)}</p><Listen {tongue} text={`${t(answer[said.answer])}. ${todo(tongue, said, upTo)}. ${t('batch')}: ${[...said.batch].join(' ')}`} /></div>
    {#each row ? ['x', 'y'] : ['x'] as side}
      <p class="letters"><span class="name">{side === 'x' ? t('pack') : t('list')}</span><span class="hidden">{side === 'x' ? said.batch : row.batch}</span>
        <span aria-hidden="true">{#each pairs as p}<b class={{ off: p.off }}>{p[side] || '\u00a0'}</b>{/each}</span></p>
    {/each}
  </div>
  <dl>
    {#if row}
      <div><dt>{t('name_it')}</dt><dd>{short(row)}</dd></div>
      <div><dt>{t('expiry')}</dt><dd>{said.exp === row.exp ? month(row.exp, tongue) : `${t('pack')}: ${said.exp ? month(said.exp, tongue) : t('not_read')}. ${t('list')}: ${month(row.exp, tongue)}`}</dd></div>
      <div><dt>{t('failed_for')}</dt><dd>{row.reason}</dd></div>
      <div><dt>{t('named_in')}</dt><dd>{month(row.month, tongue)}</dd></div>
    {:else}
      {#if said.exp}<div><dt>{t('expiry')}</dt><dd>{month(said.exp, tongue)}</dd></div>{/if}
      <p>{t('not_listed_limit')}</p>
    {/if}
    {#if expired(said.exp)}<p><strong>{t('expired')}</strong></p>{/if}
  </dl>
  <div class="foot">
    {#if took && said.answer === 'MATCH'}<button class="dark" onclick={took}>{t('took_it')}</button>{/if}
    {#if more}<button class="dark" onclick={more}>{t(ask(said.ask))}</button>{/if}
    {#if keep && said.answer !== 'MATCH'}<button onclick={keep}>{t('keep')}</button>{/if}
    {#if next}<button class="go" onclick={next}>{t('scan_next')}</button>{/if}
  </div>
</section>

<style>
  .answer { display: flex; flex-direction: column; background: var(--paper); color: var(--ink); overflow: auto; }
  .head { padding: 1.2rem min(1.5rem, 6vw); background: var(--soft); }
  .MATCH .head { background: var(--listed); color: #fff; }
  .NEAR .head { background: var(--again); }
  h2 { font-size: min(clamp(3rem, 2.4rem + 3vw, 4.6rem), 13vw); line-height: 0.9; font-weight: 800; font-stretch: 112%; letter-spacing: -0.03em; }
  h2:lang(ta), h2:lang(hi) { font-size: min(clamp(2.2rem, 2rem + 1.5vw, 3rem), 9vw); line-height: 1.2; letter-spacing: 0; }
  .todo { display: flex; align-items: center; justify-content: space-between; gap: 0.8rem; margin: 0.7rem 0 1rem; font-size: min(1.4rem, 10vw); line-height: 1.2; font-weight: 600; }
  .letters { display: grid; font-size: min(1.9rem, 9vw); line-height: 1.25; font-weight: 700; }
  .letters + .letters { margin-top: 0.3rem; }
  .name { font-size: 1rem; font-weight: 400; }
  b { display: inline-block; min-width: 0.72em; margin-right: 0.06em; text-align: center; border-radius: 0.15em; font-weight: 700; }
  .NEAR .off { background: var(--ink); color: var(--again); }
  .MATCH .off { background: #fff; color: var(--listed); }
  dl { display: grid; gap: 0.6rem; padding: 1.2rem min(1.5rem, 6vw); }
  dl div { display: grid; grid-template-columns: 7.5rem 1fr; gap: 0.75rem; }
  dt { color: var(--quiet); font-size: 1rem; }
  dd { font-weight: 600; overflow-wrap: anywhere; }
  .foot { display: grid; gap: 0.6rem; margin-top: auto; padding: 0.5rem min(1.5rem, 6vw) 1.3rem; }
  @media (max-width: 420px) { dl div { grid-template-columns: 1fr; gap: 0; } }
</style>
