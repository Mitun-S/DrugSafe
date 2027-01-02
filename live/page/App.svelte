<script>
  import { onMount } from 'svelte'
  import { find, hold, open, stock } from './engine.js'
  import { guide, own } from './text.js'
  import { code, film, samples, scanned, steps } from './tour.js'
  import { month, tongues, word } from './words.js'
  import Stage from './Stage.svelte'
  import Batch from './Batch.svelte'
  import Bill from './Bill.svelte'
  import Box from './Box.svelte'
  import Care from './Care.svelte'
  import Search from './Search.svelte'
  import Shop from './Shop.svelte'
  import Aside from './Aside.svelte'
  import Home from './Home.svelte'
  import Icon from './Icon.svelte'
  import Paper from './Paper.svelte'
  import Proof from './Proof.svelte'

  /** The guide: what the app does, to read before one dives in. */
  const reads = [['barcode_scanner', 1], ['pill', 2], ['paper', 3], ['call', 4], ['notifications', 5], ['image', 6]]
  let app = $state(null) // the place inside the app, or null outside of it
  let at = $state(0), free = $state(false), tongue = $state('en'), loaded = $state(0), lists = $state.raw(null), broken = $state(''), last = $state.raw(null), checked = $state.raw(null), title = $state(), demo = $state.raw(null)
  let full = $state(0), adding = $state(false), newest = $state(false), whole = $state(false) // the box on this page: whether it holds packs, whether more are shown now, with which list, and whether the free scan is a round
  const o = (n, ...p) => own(tongue, n, ...p)
  const step = $derived(steps[at]), now = $derived(guide(tongue, step.id)), inBox = $derived((free && whole) || (!free && (step.id === 'round' || step.id === 'new-list')))
  $effect(() => { document.documentElement.lang = tongue })
  function filled(n) { full += n; adding = false }
  /** One pack goes into the box, and the box opens. */
  async function keep() { await hold(); filled(1); if (free) whole = true; else location.hash = 'round' }
  const took = (row) => { if (row) last = row; location.hash = 'taken' }
  const scans = $derived(free || scanned.includes(step.id))

  function where() { const h = location.hash.slice(1); free = h === 'scan'; app = h === 'app' ? '' : h.startsWith('app/') ? h.slice(4) : null; const i = steps.findIndex((s) => s.id === h); at = i < 0 ? 0 : i; if (app != null) scrollTo(0, 0); else if (title) { title.focus({ preventScroll: true }); scrollTo(0, 0) } }
  const go = (i) => (location.hash = steps[i].id)
  onMount(async () => {
    where(); addEventListener('hashchange', where)
    try { demo = await samples(); const l = await open((p) => (loaded = p)); last ??= (await find('SR-13'))[0] ?? null; lists = l } catch (e) { broken = e.message }
  })
  async function check(bytes) { checked = await stock(bytes); return checked }
</script>

<svelte:head><title>{app != null ? word(tongue, 'menu') : free ? word(tongue, 'scan') : now.name} | DrugSafe-Link</title></svelte:head>

<header>
  <a class="name" href="#start">DrugSafe-Link</a>
  <label class="tongue"><span class="hidden">{word(tongue, 'language')}</span><select bind:value={tongue}>{#each Object.entries(tongues) as [k, v]}<option value={k}>{v}</option>{/each}</select></label>
  {#if app != null}<a class="button" href="#start">{o('guide')}</a>{:else}<a class="button" href="#app">{o('dive')}</a>{/if}
</header>

{#if app == null && !free && at > 0}
  <nav aria-label={o('steps')}>
    <ol>{#each steps as s, i}<li><a href="#{s.id}" class={{ past: i < at }} aria-current={i === at ? 'step' : undefined}><span class="hidden">{o('step', i + 1, steps.length, guide(tongue, s.id).name)}</span></a></li>{/each}</ol>
    <p class="small">{o('step', at + 1, steps.length, now.name)}</p>
  </nav>
{/if}

{#if app != null}
  {#if lists && demo}<Home at={app} {tongue} {lists} {demo} {full} {filled} {check} {checked} known={last} />
  {:else if broken}<main><p class="wait" role="alert">{o('broken')} <span class="small">{broken}</span></p></main>
  {:else}<main><div class="wait" role="status"><p>{o('loading')}</p><progress max="1" value={loaded}></progress><p class="small">{o('loading_size')}</p></div></main>{/if}
{:else}
<main>
  <div class="text">
    <h1 bind:this={title} tabindex="-1">{free ? o('free') : now.title}</h1>
    {#if free}
      <div class="row" role="group" aria-label={word(tongue, 'scan')}><button class={{ dark: !whole }} aria-pressed={!whole} onclick={() => (whole = false)}>{word(tongue, 'one_pack')}</button><button class={{ dark: whole }} aria-pressed={whole} onclick={() => (whole = true)}>{word(tongue, 'whole_box')}</button></div>
      <p class="intro">{o('free_how')}</p>
    {:else if step.id === 'start'}
      {#each ['front_1', 'front_2', 'front_3'] as k}<p class="intro">{o(k)}</p>{/each}
      {#if film}<p><a class="button" href={film} target="_blank" rel="noreferrer">{o('watch')}</a></p>{/if}
    {:else}
      <dl class="guide">
        <div><dt>{o('do')}</dt><dd>{now.todo}</dd></div>
        <div><dt>{o('see')}</dt><dd>{now.see}</dd></div>
        {#if step.film}<div><dt>{o('film')}</dt><dd>{#if film}<a href={film} target="_blank" rel="noreferrer">{o('at', step.film)}</a>{:else}{o('at', step.film)}{/if}</dd></div>{/if}
      </dl>
    {/if}
    {#if !free}
      <div class="row move">
        {#if !at}<a class="button go" href="#app">{o('dive')}</a>{/if}
        {#if at > 0}<button onclick={() => go(at - 1)}>{word(tongue, 'back')}</button>{/if}
        {#if at < steps.length - 1}<button class={{ go: at }} onclick={() => go(at + 1)}>{o(at ? 'next' : 'begin')}</button>{/if}
      </div>
    {/if}
  </div>

  <div class="thing">
    {#if step.id === 'start' && !free}<section class="read"><h2>{o('guide_title')}</h2>
      <ol>{#each reads as [icon, n]}<li><Icon name={icon} /><div><h3>{o(`read_${n}`)}</h3><p>{o(`read_${n}_how`)}</p></div></li>{/each}</ol></section>
    {:else if step.id === 'batch' && !free}<Batch {tongue} />
    {:else if step.id === 'proof' && !free}<Proof {tongue} />
    {:else if step.id === 'install' && !free}
      <div class="install"><ol>
        <li><b>1</b><p>{o('install_1', 'DrugSafe.apk')} <a href="{code}/releases/latest">{o('install_link')}</a></p></li>
        <li><b>2</b><p>{o('install_2')}</p></li>
        <li><b>3</b><p>{o('install_3')}</p></li>
      </ol><p class="small">{o('install_why')}</p></div>
    {:else if broken}<p class="wait" role="alert">{o('broken')} <span class="small">{broken}</span></p>
    {:else if !lists}<div class="wait" role="status"><p>{o('loading')}</p><progress max="1" value={loaded}></progress><p class="small">{o('loading_size')}</p></div>
    {:else if inBox}
      {#if !full || adding}{#key free}<Stage round old={!free} packs={free ? [] : demo.whole} upTo={free ? lists.month : lists.before} {tongue} done={filled} />{/key}{#if full}<p class="row back"><button onclick={() => (adding = false)}>{word(tongue, 'mine')}</button></p>{/if}
      {:else}
        {#if step.id === 'new-list' && !free}<div class="lists"><p>{newest ? o('used_new', month(lists.month, tongue)) : o('used_old', month(lists.before, tongue))}</p><button class={{ go: !newest }} onclick={() => (newest = !newest)}>{newest ? o('back_list', month(lists.before, tongue)) : o('take_list', month(lists.month, tongue))}</button></div>{/if}
        {@const old = !free && !(step.id === 'new-list' && newest)}
        <Box {old} upTo={old ? lists.before : lists.month} {tongue} {took} more={() => (adding = true)} />
      {/if}
    {:else if step.id === 'bill' && !free}<Bill sample={demo.bill} {tongue} added={(n) => { filled(n); location.hash = 'round' }} />
    {:else if step.id === 'paper' && !free}<Paper sample={demo.paper} {tongue} />
    {:else if scans}{#key free ? 'free' : step.id}<Stage pack={free ? '' : demo.packs[step.id]} upTo={lists.month} {tongue} done={(d) => { if (d.answer === 'MATCH') last = d.row }} took={() => took()} {keep} />{/key}
    {:else if step.id === 'taken'}{#key last?.id}<Care row={last} {tongue} />{/key}
    {:else if step.id === 'search'}<Search {lists} {tongue} {keep} />
    {:else if step.id === 'shop'}<Shop {check} {checked} {tongue} sample={demo.shop} />
    {:else if step.id === 'aside'}<Aside {checked} {check} {tongue} sample={demo.shop} />{/if}
  </div>
</main>
{/if}

<footer class={{ inside: app != null }}>
  <p class="small">{lists ? o('lists_to', month(lists.month, tongue)) : ''} {o('from_us')} <a href={code}>{o('code')}</a></p>
  <p class="small">{o('limits')}{#if tongue !== 'en'}{' ' + word(tongue, 'draft')}{/if}</p>
</footer>

<style>
  header, nav, main, footer { max-width: 78rem; margin: 0 auto; padding-inline: clamp(1rem, 4vw, 3rem); }
  header { display: flex; flex-wrap: wrap; align-items: center; gap: 0.75rem; padding-block: 0.75rem; }
  .name { margin-right: auto; color: var(--ink); font-size: 1.4rem; font-weight: 800; font-stretch: 112%; text-decoration: none; }
  .tongue select { width: auto; min-height: 3rem; }
  nav ol { display: flex; gap: 0.3rem; }
  nav > ol li { flex: 1; }
  nav > ol a { display: block; padding: 0.7rem 0; }
  nav > ol a::before { content: ''; display: block; height: 0.5rem; border-radius: 0.25rem; background: var(--edge); }
  nav a.past::before { background: #8b9bd6; }
  nav a[aria-current]::before { background: var(--action); }
  main { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1.15fr); gap: clamp(1.5rem, 5vw, 5rem); align-items: start; padding-block: 1.5rem 3rem; }
  .text { display: grid; gap: 1.25rem; position: sticky; top: 1.5rem; }
  h1:focus { outline: none; }
  .intro { max-width: 34rem; font-size: 1.25rem; }
  .guide { display: grid; gap: 1rem; max-width: 34rem; }
  .guide dt { color: var(--quiet); font-size: 1rem; }
  .guide dd { font-size: 1.25rem; line-height: 1.35; }
  .guide div:first-child dd { font-weight: 600; }
  .move button { min-width: 7rem; }
  .lists { display: grid; gap: 0.7rem; margin-bottom: 1.2rem; padding: 1.1rem; border-radius: 1rem; background: var(--soft); font-weight: 600; }
  .back { justify-content: center; margin-top: 0.8rem; }
  .read ol { margin-top: 0.8rem; border-radius: 1.2rem; background: var(--soft); }
  .read li { display: flex; gap: 1rem; padding: 1rem min(1.2rem, 4vw); color: var(--action); }
  .read li + li { border-top: 1px solid var(--edge); }
  .read li div { color: var(--ink); }
  .read h2 { font-size: min(1.5rem, 7vw); }
  .read h3 { font-size: min(1.2rem, 6.7vw); }
  .wait { display: grid; gap: 0.75rem; padding: 2rem; border-radius: 1.2rem; background: var(--soft); font-weight: 600; }
  progress { width: 100%; height: 0.8rem; accent-color: var(--action); }
  .install ol { display: grid; gap: 1.1rem; margin-bottom: 1.25rem; }
  .install li { display: grid; grid-template-columns: min(3rem, 11vw) minmax(0, 1fr); gap: 0.75rem; font-size: min(1.2rem, 7vw); }
  .install b { font-size: min(2.4rem, 11vw); line-height: 1; font-weight: 800; color: var(--action); }
  footer { display: grid; gap: 0.3rem; padding-block: 1.25rem 2rem; border-top: 1px solid var(--edge); }
  @media (max-width: 800px) {
    main { grid-template-columns: minmax(0, 1fr); gap: 1.25rem; padding-top: 0.75rem; }
    .text { position: static; gap: 0.9rem; }
    .move { position: fixed; inset: auto 0 0; z-index: 2; flex-wrap: nowrap; padding: 0.6rem 1rem; background: var(--paper); border-top: 1px solid var(--edge); }
    .move button, .move a { flex: 1; min-width: 0; padding-inline: 0.4rem; }
    footer { padding-bottom: 6rem; }
    header { gap: 0.4rem; }
    header .button, .tongue select { min-height: 2.75rem; padding: 0.3rem 0.7rem; font-size: 1rem; }
    .name { font-size: 1.15rem; }
    .guide { gap: 0.6rem; }
    .guide dd { font-size: 1.125rem; }
  }
</style>
