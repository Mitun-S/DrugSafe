<script>
  import { onMount } from 'svelte'
  import { empty, find, open, stock } from './engine.js'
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
  import Proof from './Proof.svelte'

  let at = $state(0), free = $state(false), tongue = $state('en'), loaded = $state(0), lists = $state.raw(null), broken = $state(''), last = $state.raw(null), checked = $state.raw(null), title = $state(), demo = $state.raw(null)
  let full = $state(0), newest = $state(false), whole = $state(false) // the box on this page: how many packs, with which list, and whether the free scan is a round
  async function clear() { await empty(); full = 0; newest = false }
  const step = $derived(steps[at])
  const scans = $derived(free || scanned.includes(step.id))

  function where() { const h = location.hash.slice(1); free = h === 'scan'; const i = steps.findIndex((s) => s.id === h); at = i < 0 ? 0 : i; if (title) { title.focus({ preventScroll: true }); scrollTo(0, 0) } }
  const go = (i) => (location.hash = steps[i].id)
  onMount(async () => {
    where(); addEventListener('hashchange', where)
    try { demo = await samples(); const l = await open((p) => (loaded = p)); last ??= (await find('SR-13'))[0] ?? null; lists = l } catch (e) { broken = e.message }
  })
  async function check(bytes) { checked = await stock(bytes); return checked }
</script>

<svelte:head><title>{free ? 'Scan' : step.name} | DrugSafe-Link</title></svelte:head>

<header>
  <a class="name" href="#start">DrugSafe-Link</a>
  <label class="tongue"><span class="hidden">Language of the scan</span><select bind:value={tongue}>{#each Object.entries(tongues) as [k, v]}<option value={k}>{v}</option>{/each}</select></label>
  {#if free}<a class="button" href="#start">Take the tour</a>{:else}<a class="button" href="#scan">Just let me scan</a>{/if}
</header>

{#if !free}
  <nav aria-label="Steps of the tour">
    <ol>{#each steps as s, i}<li><a href="#{s.id}" class={{ past: i < at }} aria-current={i === at ? 'step' : undefined}><span class="hidden">Step {i + 1}: {s.name}</span></a></li>{/each}</ol>
    <p class="small">Step {at + 1} of {steps.length}: {step.name}</p>
  </nav>
{/if}

<main>
  <div class="text">
    <h1 bind:this={title} tabindex="-1">{free ? 'Scan a medicine pack' : step.title}</h1>
    {#if free}
      <div class="row" role="group" aria-label="What to scan"><button class={{ dark: !whole }} aria-pressed={!whole} onclick={() => (whole = false)}>{word(tongue, 'one_pack')}</button><button class={{ dark: whole }} aria-pressed={whole} onclick={() => (whole = true)}>{word(tongue, 'whole_box')}</button></div>
      <p class="intro">Hold the side with the batch number in front of the camera, or choose a photo.</p>
    {:else if step.id === 'start'}
      <p class="intro">Show your medicines to the camera once. DrugSafe finds what no eye can see: a batch that failed a government test, a combination that an order names, the same ingredient twice, two medicines that need a question first.</p>
      <p class="intro">Every month a new official list comes out. Then the whole box is checked again.</p>
      <p class="intro">Twelve short steps show everything. You need no medicine for it. All of it runs inside your browser.</p>
      {#if film}<p><a class="button" href={film} target="_blank" rel="noreferrer">Watch the film (4 minutes)</a></p>{/if}
    {:else}
      <dl class="guide">
        <div><dt>Do this</dt><dd>{step.todo}</dd></div>
        <div><dt>You should see</dt><dd>{step.see}</dd></div>
        {#if step.film}<div><dt>In the film</dt><dd>{#if film}<a href={film} target="_blank" rel="noreferrer">at {step.film}</a>{:else}at {step.film}{/if}</dd></div>{/if}
      </dl>
    {/if}
    {#if tongue !== 'en' && (scans || step.id === 'taken')}<p class="small">The Tamil and Hindi texts are drafts. No native speaker has checked them yet.</p>{/if}
    {#if !free}
      <div class="row move">
        {#if at > 0}<button onclick={() => go(at - 1)}>Back</button>{/if}
        {#if at < steps.length - 1}<button class="go" onclick={() => go(at + 1)}>{at ? 'Next' : 'Start the tour'}</button>{/if}
      </div>
    {/if}
  </div>

  <div class="thing">
    {#if step.id === 'start' && !free}<img class="front" width="1019" height="806" src={demo?.packs.match ?? null} alt="A cough syrup label with its batch number, SR-13" />
      <p class="small">Drawn label with a real failed batch: Coldrif syrup, SR-13. The World Health Organization warned about it in October 2025.</p>
    {:else if step.id === 'batch' && !free}<Batch />
    {:else if step.id === 'proof' && !free}<Proof />
    {:else if step.id === 'install' && !free}
      <div class="install"><ol>
        <li><b>1</b><p>On the phone, open <a href="{code}/releases/latest">the newest release</a> and tap <strong>DrugSafe.apk</strong>.</p></li>
        <li><b>2</b><p>Android asks if this source may install apps. Allow it for your browser, then go back.</p></li>
        <li><b>3</b><p>Tap <strong>Install</strong>, open the app and allow the camera. You can turn on airplane mode: the app has no permission to use the internet.</p></li>
      </ol><p class="small">Android 8 or newer. The app is not in the Play Store, that is why Android asks.</p></div>
    {:else if broken}<p class="wait" role="alert">The page could not load its reader ({broken}). Load the page again, or use a newer browser.</p>
    {:else if !lists}<div class="wait" role="status"><p>Loading the lists and the reader, once</p><progress max="1" value={loaded}></progress><p class="small">About 23 MB. After that the page works without internet.</p></div>
    {:else if (free && whole) || step.id === 'round' || step.id === 'new-list'}
      {#if !full}<Stage round old={!free} packs={free ? [] : demo.whole} upTo={free ? lists.month : lists.before} {tongue} done={(n) => (full = n)} />
      {:else}
        {#if step.id === 'new-list' && !free}<div class="lists"><p>{newest ? `The list of ${month(lists.month)} is in use.` : `The box was checked with the lists up to ${month(lists.before)}.`}</p><button class={{ go: !newest }} onclick={() => (newest = !newest)}>{newest ? `Back to ${month(lists.before)}` : `Take the list of ${month(lists.month)}`}</button></div>{/if}
        {@const old = !free && !(step.id === 'new-list' && newest)}
        <Box {old} upTo={old ? lists.before : lists.month} {tongue} more={clear} />
      {/if}
    {:else if step.id === 'bill' && !free}<Bill sample={demo.bill} {tongue} added={(n) => { full += n; location.hash = 'round' }} />
    {:else if scans}{#key free ? 'free' : step.id}<Stage pack={free ? '' : demo.packs[step.id]} upTo={lists.month} {tongue} done={(d) => { if (d.answer === 'MATCH') last = d.row }} took={() => (location.hash = 'taken')} />{/key}
    {:else if step.id === 'taken'}{#key last?.id}<Care row={last} {tongue} />{/key}
    {:else if step.id === 'search'}<Search {lists} {tongue} />
    {:else if step.id === 'shop'}<Shop {check} {checked} sample={demo.shop} />
    {:else if step.id === 'aside'}<Aside {checked} {check} sample={demo.shop} />{/if}
  </div>
</main>

<footer>
  <p class="small">{lists ? `Official lists up to ${month(lists.month)}.` : ''} A public good from team codersnextDoor. <a href={code}>Code, data sources and limits</a></p>
  <p class="small">This page does not diagnose, and "Not listed" is not a promise about a medicine. In an emergency call 112.</p>
</footer>

<style>
  header, nav, main, footer { max-width: 78rem; margin: 0 auto; padding-inline: clamp(1rem, 4vw, 3rem); }
  header { display: flex; align-items: center; gap: 0.75rem; padding-block: 0.75rem; }
  .name { margin-right: auto; color: var(--ink); font-size: 1.4rem; font-weight: 800; font-stretch: 112%; text-decoration: none; }
  .tongue select { width: auto; min-height: 3rem; }
  nav ol { display: flex; gap: 0.3rem; }
  nav li { flex: 1; }
  nav a { display: block; padding: 0.7rem 0; }
  nav a::before { content: ''; display: block; height: 0.5rem; border-radius: 0.25rem; background: var(--edge); }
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
  .front { display: block; width: 100%; border-radius: 1.2rem; margin-bottom: 0.6rem; }
  .wait { display: grid; gap: 0.75rem; padding: 2rem; border-radius: 1.2rem; background: var(--soft); font-weight: 600; }
  progress { width: 100%; height: 0.8rem; accent-color: var(--action); }
  .install ol { display: grid; gap: 1.1rem; margin-bottom: 1.25rem; }
  .install li { display: grid; grid-template-columns: 3rem 1fr; gap: 0.75rem; font-size: 1.2rem; }
  .install b { font-size: 2.4rem; line-height: 1; font-weight: 800; color: var(--action); }
  footer { display: grid; gap: 0.3rem; padding-block: 1.25rem 2rem; border-top: 1px solid var(--edge); }
  @media (max-width: 800px) {
    main { grid-template-columns: minmax(0, 1fr); gap: 1.25rem; padding-top: 0.75rem; }
    .text { position: static; gap: 0.9rem; }
    .move { position: fixed; inset: auto 0 0; z-index: 2; flex-wrap: nowrap; padding: 0.6rem 1rem; background: var(--paper); border-top: 1px solid var(--edge); }
    .move button { flex: 1; }
    footer { padding-bottom: 6rem; }
    header { gap: 0.4rem; }
    header .button, .tongue select { min-height: 2.75rem; padding: 0.3rem 0.7rem; font-size: 1rem; }
    .name { font-size: 1.15rem; }
    .guide { gap: 0.6rem; }
    .guide dd { font-size: 1.125rem; }
  }
</style>
