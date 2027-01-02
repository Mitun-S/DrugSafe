<script>
  import { care } from './engine.js'
  import { short, word } from './words.js'
  let { row, tongue } = $props()
  const t = (n, ...p) => word(tongue, n, ...p)
  let when = $state('today'), card = $state(false)
  const text = (f) => (tongue !== 'en' && f[tongue]) || f.en
  const c = $derived(row ? care(row.id, word('en', when)) : null)
</script>

{#await c then c}{#if c}
  <section class="care">
    <p class="small">{short(row)}, {t('batch')} <span class="one">{row.batch}</span></p>
    <p class={['say', { now: c.now }]}>{text(c.say)}</p>
    <div class="row"><a class="button dark" href="tel:{c.emergency}">{t('call', c.emergency)}</a><a class="button" href="tel:{c.ambulance}">{t('call_ambulance', c.ambulance)}</a><a class="button" href="tel:{c.poison}">{t('call_poison', c.poison)}</a></div>
    <h2>{t('signs')}</h2>
    <ul>{#each c.signs as s}<li>{text(s)} <a class="from" href={s.link} target="_blank" rel="noreferrer">{s.source}</a></li>{/each}</ul>
    <fieldset><legend>{t('when_taken')}</legend><div class="row">{#each ['today', 'yesterday', 'earlier'] as w}<label class={['button', { chosen: when === w }]}><input class="hidden" type="radio" name="when" value={w} bind:group={when} />{t(w)}</label>{/each}</div></fieldset>
    <button class="go" onclick={() => (card = !card)} aria-expanded={card}>{t('doctor_card')}</button>
    {#if card}<dl class="card"><h2>{t('for_doctor')}</h2>{#each c.card as [k, v]}<div><dt>{k}</dt><dd>{v}</dd></div>{/each}</dl>{/if}
    <p class="small">{t('from_pages', c.say.source)}</p>
  </section>
{/if}{/await}

<style>
  .care { display: grid; grid-template-columns: minmax(0, 1fr); gap: 1rem; }
  .say { font-size: min(1.6rem, 10.5vw); line-height: 1.2; font-weight: 700; }
  .say:lang(ta) { font-size: min(1.6rem, 9.5vw); }
  .now { padding: 1.1rem min(1.25rem, 5vw); border-radius: 1rem; background: var(--listed); color: #fff; }
  ul { display: grid; gap: 0.6rem; }
  li { padding-left: 1.1rem; text-indent: -1.1rem; }
  li::before { content: ''; display: inline-block; width: 0.5rem; height: 0.5rem; margin-right: 0.6rem; border-radius: 50%; background: var(--listed); vertical-align: 0.1em; }
  .from { font-size: 1rem; }
  fieldset { margin: 0; padding: 0; border: 0; }
  legend { padding: 0 0 0.5rem; font-weight: 600; }
  .chosen { background: var(--ink); color: #fff; }
  .row label:focus-within { outline: 3px solid var(--action); outline-offset: 3px; }
  .card { display: grid; gap: 0.6rem; padding: 1.25rem; border: 2px solid var(--ink); border-radius: 1rem; }
  .card div { display: grid; grid-template-columns: min(10rem, 40%) minmax(0, 1fr); gap: 0.75rem; }
  dt { color: var(--quiet); font-size: 1rem; }
  dd { font-weight: 600; overflow-wrap: anywhere; }
  @media (max-width: 480px) { .card div { grid-template-columns: 1fr; gap: 0; } }
</style>
