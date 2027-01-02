<script>
  // The app in the browser: the same menu, the same places and the same code as on the phone. Every place also has a sample to try.
  import { care, hold } from './engine.js'
  import { own } from './text.js'
  import { code } from './tour.js'
  import { month, word } from './words.js'
  import Bill from './Bill.svelte'
  import Box from './Box.svelte'
  import Care from './Care.svelte'
  import Icon from './Icon.svelte'
  import Paper from './Paper.svelte'
  import Search from './Search.svelte'
  import Shop from './Shop.svelte'
  import Stage from './Stage.svelte'
  let { at, tongue, lists, demo, full, filled, check, checked, known } = $props()
  const t = (n, ...p) => word(tongue, n, ...p), o = (n, ...p) => own(tongue, n, ...p)
  const go = (to) => (location.hash = to ? `app/${to}` : 'app')
  let row = $state.raw(null), calls = $state.raw(null)
  $effect(() => { if (known) care(known.id).then((c) => (calls = c)) })
  const took = (r) => { if (r) row = r; go('taken') }
  async function keep() { await hold(); filled(1); go('mine') }
  const names = { scan: 'mine_scan', type: 'type_batch', recalls: 'recalls', paper: 'paper', card: 'card', mine: 'mine', round: 'box_start', bill: 'bill', throw: 'throw_away', stock: 'shop', taken: 'took_it' }
  const places = [['scan', 'barcode_scanner', 'scan'], ['mine', 'pill', 'mine'], ['recalls', 'notifications', 'recalls'], ['', 'menu', 'menu']]
  const menu = $derived([
    ['g_check', [['scan', 'barcode_scanner', 'm_scan'], ['type', 'keyboard', 'm_type'], ['recalls', 'notifications', 'm_recalls']]],
    ['g_doctor', [['paper', 'paper', 'm_paper'], ['card', 'paper', 'm_card']]],
    ['g_home', [['mine', 'pill', 'm_mine'], ['round', 'barcode_scanner', 'm_round'], ['bill', 'image', 'm_bill'], ['throw', 'pill', 'm_throw']]],
    ['g_lists', [['stock', 'paper', 'm_shop']]],
  ])
  const inMine = $derived(at === 'mine' || at === 'card')
</script>

<div class="app">
  <nav class="places" aria-label={t('menu')}>{#each places as [id, icon, name]}<a href="#app{id && '/' + id}" aria-current={at === id || (id === 'mine' && ['card', 'round'].includes(at)) ? 'page' : undefined}><Icon name={icon} /><span>{t(name)}</span></a>{/each}</nav>
  <main>
    {#if names[at]}<h1 tabindex="-1">{t(names[at])}</h1>{/if}
    {#if at === 'scan'}<Stage pack={demo.packs.match} upTo={lists.month} {tongue} typeAt="#app/type" done={(d) => { if (d.answer === 'MATCH') row = d.row }} took={() => took()} {keep} /><p class="small">{o('front_label')}</p>
    {:else if at === 'type'}<Search only="type" {lists} {tongue} {keep} />
    {:else if at === 'recalls'}<Search only="recalls" {lists} {tongue} />
    {:else if at === 'paper'}<Paper sample={demo.paper} {tongue} />
    {:else if inMine && full}{#key at}<Box upTo={lists.month} {tongue} {took} show={at === 'card' ? 'card' : ''} more={() => go('round')} />{/key}<p class="small">{o('box_gone')}</p>
    {:else if inMine}<p class="lead">{t('box_empty')}</p><p><a class="button go" href="#app/round">{t('box_start')}</a></p>
    {:else if at === 'round'}<Stage round packs={demo.whole} upTo={lists.month} {tongue} done={(n) => { filled(n); go('mine') }} />
    {:else if at === 'bill'}<Bill sample={demo.bill} {tongue} added={(n) => { filled(n); go('mine') }} />
    {:else if at === 'throw'}<section class="note">{#each ['throw_1', 'throw_2', 'throw_3', 'throw_4'] as s}<p>{t(s)}</p>{/each}<p class="small">{t('from_pages', t('throw_from'))}</p></section>
    {:else if at === 'stock'}<Shop {check} {checked} {tongue} sample={demo.shop} />
    {:else if at === 'taken' && row}{#key row.id}<Care {row} {tongue} />{/key}
    {:else}
      <h1 tabindex="-1">{t('menu')}</h1>
      <div class="groups">
        {#each menu as [name, all]}{@render group(name, all)}{/each}
        <section><h2>{t('g_help')}</h2>{#if calls}<ul>
          <li><a href="tel:{calls.emergency}"><Icon name="call" /><span><strong>{t('call', calls.emergency)}</strong>{t('m_help')}</span></a></li>
          <li><a href="tel:{calls.ambulance}"><Icon name="call" /><span><strong>{t('call_ambulance', calls.ambulance)}</strong></span></a></li>
          <li><a href="tel:{calls.poison}"><Icon name="call" /><span><strong>{t('call_poison', calls.poison)}</strong>{t('m_poison')}</span></a></li>
        </ul>{/if}</section>
      </div>
    {/if}
  </main>
</div>

{#snippet group(name, all)}<section><h2>{t(name)}</h2><ul>
  {#each all as [id, icon, below]}<li><a href="#app/{id}"><Icon name={icon} /><span><strong>{t(names[id])}</strong>{t(below)}</span></a></li>{/each}
  {#if name === 'g_lists'}<li><a href="{code}/releases/latest" target="_blank" rel="noreferrer"><Icon name="notifications" /><span><strong>{t('pass')}</strong>{o('phone_only')}</span></a></li>{/if}
</ul></section>{/snippet}

<style>
  .app { max-width: 78rem; margin: 0 auto; padding-inline: clamp(1rem, 4vw, 3rem); }
  .places { display: flex; gap: 0.5rem; padding-block: 0.5rem 1rem; }
  .places a { display: flex; align-items: center; gap: 0.5rem; min-height: 3rem; padding: 0.3rem 1rem; border-radius: 1rem; color: var(--quiet); font-weight: 600; text-decoration: none; }
  .places a[aria-current] { background: var(--soft); color: var(--ink); }
  main { display: grid; grid-template-columns: minmax(0, 44rem); gap: 1.1rem; padding-bottom: 3rem; }
  main:has(.groups) { grid-template-columns: minmax(0, 1fr); }
  h1:focus { outline: none; }
  .lead { font-size: min(1.3rem, 6.7vw); }
  .groups { columns: 2; column-gap: 2rem; }
  section { break-inside: avoid; margin-bottom: 1.4rem; }
  .groups h2 { margin-bottom: 0.5rem; font-size: min(1.3rem, 6.7vw); }
  ul { border-radius: 1rem; background: var(--soft); overflow: hidden; }
  li + li { border-top: 1px solid var(--edge); }
  li a { display: flex; align-items: center; gap: 1rem; min-height: 4rem; padding: 0.8rem 1rem; color: var(--action); text-decoration: none; }
  li span { min-width: 0; color: var(--quiet); }
  li strong { display: block; color: var(--ink); font-size: min(1.125rem, 6.7vw); }
  @media (max-width: 800px) {
    .groups { columns: 1; }
    .places { position: fixed; inset: auto 0 0; z-index: 2; gap: 0; padding: 0.3rem 0.3rem; background: var(--paper); border-top: 1px solid var(--edge); }
    .places a { flex: 1 1 0; flex-direction: column; justify-content: center; gap: 0.1rem; min-width: 0; padding: 0.3rem 0.1rem; font-size: min(0.85rem, 3.4vw); text-align: center; line-height: 1.15; }
    main { padding-bottom: 2rem; }
  }
</style>
