<script>
  import { find, typed } from './engine.js'
  import { own } from './text.js'
  import { month, short, word } from './words.js'
  import Answer from './Answer.svelte'
  /** [only]: 'type' for the three fields, 'recalls' for the lists. Without it both, and filled in as in the film. */
  let { lists, tongue, keep, only = '' } = $props()
  // svelte-ignore state_referenced_locally
  let batch = $state(only ? '' : 'SR-13'), exp = $state(only ? '' : '04/2027'), name = $state(only ? '' : 'Coldrif'), said = $state.raw(null), text = $state(''), rows = $state.raw(null)
  const t = (n, ...p) => word(tongue, n, ...p)
  async function check(e) { e.preventDefault(); said = batch.trim() ? await typed(batch, name, exp) : null }
  async function look() { const asked = text; const r = asked.trim().length > 1 ? await find(asked) : null; if (asked === text) rows = r }
  const shown = $derived((rows ?? lists.newest).slice(0, 8))
</script>

{#if only !== 'recalls'}<form onsubmit={check}>
  <label>{t('batch')}<input bind:value={batch} maxlength="40" autocomplete="off" /></label>
  <label>{t('expiry')}<input bind:value={exp} maxlength="10" placeholder={t('type_like')} autocomplete="off" /></label>
  <label>{t('name_it')}<input bind:value={name} maxlength="80" autocomplete="off" /></label>
  <button class="go">{t('check')}</button>
</form>
{#if said}<div class="said"><Answer {said} upTo={lists.month} {tongue} {keep} /></div>{/if}{/if}

{#if only !== 'type'}<label class="find">{t('search')}<input type="search" bind:value={text} oninput={look} maxlength="60" autocomplete="off" /></label>
<p class="small" aria-live="polite">{rows ? (rows.length ? own(tongue, 'found', rows.length) : t('nothing', month(lists.month, tongue))) : own(tongue, 'newest', month(lists.month, tongue), lists.newest.length)}</p>
<ul>{#each shown as r (r.id)}<li><strong>{r.batch}</strong><span>{short(r)}</span><span class="small">{r.maker}. {r.reason}</span></li>{/each}</ul>{/if}

<style>
  form { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(8rem, 100%), 1fr)); gap: 0.9rem; }
  form label:last-of-type, form button { grid-column: 1 / -1; }
  .said { margin-top: 1rem; border-radius: 1.2rem; overflow: hidden; border: 1px solid var(--edge); }
  .find { margin: 2rem 0 0.4rem; }
  ul { margin-top: 0.5rem; }
  li { display: grid; gap: 0.1rem; padding: 0.75rem 0; border-top: 1px solid var(--edge); overflow-wrap: anywhere; }
  strong { font-size: 1.3rem; }
</style>
