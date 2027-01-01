<script>
  import { month, word } from './words.js'
  let { check, checked, sample } = $props()
  const why = { BIG: 'shop_big', KIND: 'shop_kind', COLUMN: 'shop_column', EMPTY: 'shop_empty' }
  let over = $state(false), copied = $state(false)
  const use = async (f) => f && check(await f.arrayBuffer())
  const listed = $derived(checked?.found?.filter((f) => f.answer === 'MATCH') ?? []), near = $derived(checked?.found?.filter((f) => f.answer === 'NEAR') ?? [])
</script>

<div class={['drop', { over }]} role="group" aria-label="Stock file" ondragover={(e) => { e.preventDefault(); over = true }} ondragleave={() => (over = false)} ondrop={(e) => { e.preventDefault(); over = false; use(e.dataTransfer.files[0]) }}>
  <button class="go" onclick={() => check(sample)}>Use the sample stock file</button>
  <label class="button"><input class="hidden" type="file" accept=".csv,text/csv" onchange={(e) => use(e.currentTarget.files[0])} />{word('en', 'shop_pick')}</label>
  <p class="small">{word('en', 'shop_what').replace('this phone', 'this page')} The sample shop is made up, its listed batches are real.</p>
</div>

{#if checked?.why}<p role="alert"><strong>{word('en', why[checked.why] ?? 'shop_kind')}</strong></p>
{:else if checked}
  <p class="sum" aria-live="polite"><strong>{listed.length}</strong> listed and <strong>{near.length}</strong> to look at again, in {checked.lines.toLocaleString('en-IN')} lines</p>
  <ul>{#each [...listed, ...near].slice(0, 12) as f}<li class={f.answer}><strong>{f.batch}</strong><span>{f.name}</span><span class="small">{f.answer === 'MATCH' ? `Listed. ${(f.row?.reason ?? '').replace(/\.?\s*$/, '.')}` : 'Look again. Compare name, maker and expiry with the pack.'}{f.exp ? ` Expiry ${month(f.exp)}.` : ''}{f.from ? ` From ${f.from}.` : ''}</span></li>{/each}</ul>
  {#if listed.length + near.length > 12}<p class="small">The first 12 are shown.</p>{/if}
  <details><summary>Note for the return</summary><pre>{checked.note}</pre><button onclick={async () => { await navigator.clipboard.writeText(checked.note); copied = true }}>{copied ? 'Copied' : 'Copy the note'}</button></details>
{/if}

<style>
  .drop { display: flex; flex-wrap: wrap; gap: 0.6rem; padding: 1.25rem; border: 2px dashed var(--edge); border-radius: 1.2rem; }
  .over { border-color: var(--action); background: var(--soft); }
  .drop p { flex-basis: 100%; }
  .button:focus-within { outline: 3px solid var(--action); outline-offset: 3px; }
  .sum { margin: 1.25rem 0 0.75rem; font-size: 1.3rem; }
  li { display: grid; gap: 0.1rem; padding: 0.7rem 1rem; border-radius: 0.7rem; background: var(--soft); overflow-wrap: anywhere; }
  li + li { margin-top: 0.4rem; }
  .MATCH strong { justify-self: start; padding: 0 0.5rem; border-radius: 0.3rem; background: var(--listed); color: #fff; }
  .NEAR strong { justify-self: start; padding: 0 0.5rem; border-radius: 0.3rem; background: var(--again); }
  details { margin-top: 1rem; }
  summary { min-height: 2.75rem; font-weight: 600; cursor: pointer; }
  pre { max-height: 20rem; overflow: auto; padding: 1rem; border-radius: 0.8rem; background: var(--soft); font: inherit; font-size: 1rem; white-space: pre-wrap; }
</style>
