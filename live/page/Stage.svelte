<script>
  // The scan: a sample pack, the camera or a photo. All three go through the app's own code in the worker.
  import { onDestroy } from 'svelte'
  import { dots, look, more as open, next as fresh, photo, ready, start } from './engine.js'
  import { own } from './text.js'
  import { ask, counted, hint, month, word } from './words.js'
  import Answer from './Answer.svelte'
  /** [round]: pack after pack for the whole box. [packs] are the samples for it, [old]: with the lists of one month ago. */
  let { pack, packs = [], round = false, old = false, upTo, tongue, done = () => {}, took, keep, typeAt = '#search' } = $props()

  const t = (n, ...p) => word(tongue, n, ...p), o = (n, ...p) => own(tongue, n, ...p)
  const none = { batch: '', exp: '', hint: null, ask: null, choose: false, marks: [] }
  let from = $state('rest'), now = $state.raw(none), said = $state.raw(null), trouble = $state(''), wide = $state(4), tall = $state(3), stillUrl = $state(''), ms = $state(0)
  let video = $state(), stream = null, turn = 0, count = $state(0), same = $state(false)

  function clear() { now = none; said = null; trouble = ''; ms = 0; count = 0; same = false }
  function stop() { turn++; stream?.getTracks().forEach((x) => x.stop()); stream = null }
  onDestroy(stop)
  async function begin(what) { stop(); clear(); from = what; await (round ? start(old) : fresh()); return ++turn }
  async function finish() { const n = count; stop(); await ready(); done(n) }
  const felt = () => navigator.vibrate?.(60)

  /** One camera picture after the other. The answer stays until the person goes on, and for two more seconds it can only become stronger. */
  async function watch(mine, grab) {
    const t0 = performance.now()
    while (mine === turn) {
      const image = grab()
      if (!image) { await new Promise((r) => setTimeout(r, 80)); continue }
      const w = image.width, h = image.height; let n
      try { n = await look(image) } catch (e) { trouble = e.message; return }
      if (mine !== turn) return
      if (n?.rests) { if (!said?.ask) { stream?.getTracks().forEach((x) => x.stop()); stream = null } return }
      if (n) {
        wide = w; tall = h; now = n; same = n.again; if (n.packs > count) felt(); count = n.packs
        if (round) onward(mine); else if (n.done) { if (!said) { ms = Math.round(performance.now() - t0); felt() } said = n.done; done(n.done) }
      }
      await new Promise((r) => setTimeout(r, 0))
    }
  }
  /** The samples of a round change by themselves, as soon as a pack is counted. One that cannot be read does not hold up the others. */
  let images = [], shown = 0, since = 0, before = 0
  function onward(mine) {
    if (from !== 'sample' || (count <= before && performance.now() - since < 20_000)) return
    before = count; since = performance.now(); shown++
    if (shown < images.length) stillUrl = packs[shown]; else { shown = images.length - 1; if (mine === turn) finish() }
  }
  async function samples() {
    const mine = await begin('sample'); stillUrl = packs[0]; shown = 0; before = 0
    images = await Promise.all(packs.map(async (u) => { const i = new Image(); i.src = u; await i.decode(); return i })); since = performance.now()
    watch(mine, () => dots(images[shown], images[shown].naturalWidth, images[shown].naturalHeight))
  }
  async function sample() {
    const mine = await begin('sample'); stillUrl = pack
    const img = new Image(); img.src = pack; await img.decode()
    watch(mine, () => dots(img, img.naturalWidth, img.naturalHeight))
  }
  const view = () => (video?.videoWidth ? dots(video, video.videoWidth, video.videoHeight) : null)
  async function camera() {
    const mine = await begin('camera')
    try { stream = await navigator.mediaDevices.getUserMedia({ audio: false, video: { facingMode: { ideal: 'environment' }, width: { ideal: 1280 }, height: { ideal: 960 } } }) }
    catch (e) { trouble = o(e.name === 'NotFoundError' || !navigator.mediaDevices ? 'no_camera' : 'camera_off'); from = 'rest'; return }
    if (mine !== turn) return stop()
    video.srcObject = stream; await video.play()
    watch(mine, view)
  }
  /** The person wants to show the missing fact of a near match. What was read stays. */
  async function more() { const mine = ++turn; said = null; await open(); watch(mine, view) }
  async function check(mine, image) {
    const a = await photo(image); if (mine !== turn) return
    if (a.answer === 'UNREAD') trouble = a.hint ? t(hint(a.hint)) : t('photo_none'); else { said = { ...a, ask: null }; ms = a.ms; done(a) }
  }
  function still(url) { if (stillUrl.startsWith('blob:') && from === 'photo') URL.revokeObjectURL(stillUrl); stillUrl = url }
  async function file(e) {
    const f = e.currentTarget.files[0]; e.currentTarget.value = ''; if (!f) return
    const url = URL.createObjectURL(f); still(url); const mine = await begin('photo'); stillUrl = url
    let b; try { b = await createImageBitmap(f, { imageOrientation: 'from-image' }) } catch { trouble = t('photo_bad'); return }
    check(mine, dots(b, b.width, b.height, 1600))
  }
  /** One picture of all that is in view, checked like a chosen photo. */
  async function shoot() {
    const image = view(); if (!image) return
    const c = new OffscreenCanvas(image.width, image.height); c.getContext('2d').putImageData(image, 0, 0); const url = URL.createObjectURL(await c.convertToBlob())
    const mine = await begin('photo'); stillUrl = url; check(mine, image)
  }
  function again() { stop(); clear(); from = 'rest'; fresh() }
  const points = (q) => q[0].map((x, i) => `${x},${q[1][i]}`).join(' ')
  const line = $derived(trouble || (round && now.done ? t(same ? 'round_same' : 'round_next') : now.choose ? t('choose_way') : now.ask ? t(ask(now.ask)) : now.hint ? t(hint(now.hint)) : t(now.batch || now.exp || from === 'photo' ? 'reading' : 'hint_medicine')))
  const shownUrl = $derived(from === 'photo' || (round && from === 'sample') ? stillUrl : pack || packs[0])
</script>

<div class={['stage', { full: from === 'camera' }]} data-from={from}>
  {#if said}<div class="over"><Answer {said} {upTo} {tongue} next={again} {took} {keep} more={from === 'camera' && said.ask ? more : null} /><p class="ms">{o('took_time', (ms / 1000).toFixed(1))}</p></div>{/if}
  <div class="view" hidden={!!said}>
    {#if from === 'camera'}<!-- svelte-ignore a11y_media_has_caption --><video bind:this={video} muted playsinline></video>
    {:else if shownUrl}<img src={shownUrl} alt="" />{/if}
    {#if from !== 'rest' && from !== 'photo'}<svg viewBox="0 0 {wide} {tall}" preserveAspectRatio="xMidYMid {from === 'camera' ? 'slice' : 'meet'}" aria-hidden="true">{#each now.marks as q}{#each [26, 18, 10, 0] as w}<polygon points={points(q)} stroke-width={w} vector-effect="non-scaling-stroke" class={{ glow: w }} />{/each}{/each}</svg>{/if}
    <p class="upto">{t('list_of', month(upTo, tongue))}</p>
  </div>
  <div class="panel" hidden={!!said}>
    {#if from === 'rest'}
      <div class="ways">
        {#if round && packs.length}<button class="go wide" onclick={samples}>{o('show_packs', packs.length)}</button>{:else if pack}<button class="go wide" onclick={sample}>{o('scan_this')}</button>{/if}
        <button class={{ wide: round }} onclick={camera}>{o('camera')}</button>
        {#if !round}<label class="button"><input type="file" accept="image/*" class="hidden" onchange={file} />{t('choose_photo')}</label>{/if}
      </div>
      {#if trouble}<p class="trouble" role="alert">{trouble}</p>{/if}
      <p class="stay">{o('stays')}</p>
    {:else}
      <p class="pill">{#if now.batch || now.exp}<span>{#if now.batch}<b>{now.batch}</b>{/if}{#if now.exp}{month(now.exp, tongue)}{/if}</span>{/if}</p>
      <p class="lead" aria-live="polite">{line}</p>
      {#if round}<div class="done"><p class="count" aria-live="polite">{counted(tongue, 'packs', count)}</p><button class="white" disabled={!count} onclick={finish}>{t('ready')}</button></div>{/if}
      <div class="others">
        <button onclick={again}>{t('back')}</button>
        {#if from === 'camera' && !round}<label class={['button', { white: now.choose }]}><input type="file" accept="image/*" class="hidden" onchange={file} />{t('choose_photo')}</label><button class={{ white: now.choose }} onclick={shoot}>{t('take_photo')}</button>{/if}
        {#if from === 'camera' && (now.choose || !round)}<a class={['button', { white: now.choose }]} href={typeAt}>{t('type_batch')}</a>{/if}
      </div>
    {/if}
  </div>
</div>

<style>
  .stage { position: relative; display: flex; flex-direction: column; width: 100%; max-width: 27rem; min-height: 40rem; margin: 0 auto; border-radius: 1.6rem; overflow: hidden; background: var(--night); color: var(--night-ink); }
  .view { position: relative; flex: 1; min-height: 20rem; }
  img, video, svg { position: absolute; inset: 0; width: 100%; height: 100%; object-fit: contain; }
  polygon { fill: none; stroke: rgb(191 212 255 / 0.12); stroke-linejoin: round; }
  polygon:not(.glow) { fill: rgb(191 212 255 / 0.3); stroke: none; }
  .upto { position: absolute; top: 0.9rem; left: 0.9rem; padding: 0.35rem 0.9rem; border-radius: 1.5rem; background: rgb(14 23 38 / 0.85); font-size: 1rem; }
  .panel { position: relative; padding: 1.1rem min(1.25rem, 5vw) 1.25rem; }
  .full { justify-content: flex-end; }
  .full .view { position: absolute; inset: 0; }
  .full video { object-fit: cover; }
  .full .panel { padding-top: 4rem; background: linear-gradient(transparent, rgb(14 23 38 / 0.85) 40%, rgb(14 23 38 / 0.97)); }
  .ways { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(8rem, 100%), 1fr)); gap: 0.6rem; }
  .wide { grid-column: 1 / -1; }
  .panel button, .panel .button { background: var(--night-soft); color: var(--night-ink); }
  .panel .go { background: #a9bcff; color: var(--ink); }
  .panel .white { background: #fff; color: var(--ink); }
  .button:focus-within { outline: 3px solid #a9bcff; outline-offset: 3px; }
  .pill { min-height: 2.9rem; margin-bottom: 0.6rem; text-align: center; }
  .pill span { display: inline-flex; flex-wrap: wrap; align-items: baseline; justify-content: center; gap: 0 0.9rem; max-width: 100%; padding: 0.4rem min(1.2rem, 4vw); border-radius: 1.5rem; background: #fff; color: var(--quiet); font-weight: 600; overflow-wrap: anywhere; }
  .pill b { color: var(--ink); font-size: min(1.35rem, 8vw); } /* a batch stays in one line */
  .lead { min-height: 2rem; font-size: min(1.4rem, 9.5vw); line-height: 1.2; font-weight: 600; text-align: center; }
  .done { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 0.6rem; margin-top: 0.8rem; }
  .count { font-size: 2rem; line-height: 1.1; font-weight: 800; }
  .others { display: flex; flex-wrap: wrap; justify-content: center; gap: 0.5rem; margin-top: 1rem; }
  .others > * { padding-inline: 1rem; }
  .stay { margin-top: 0.8rem; color: var(--night-quiet); font-size: 1rem; }
  .trouble { margin-top: 0.8rem; font-weight: 600; }
  [hidden] { display: none; }
  .over { flex: 1; display: flex; flex-direction: column; background: var(--paper); color: var(--ink); animation: up 0.18s ease-out; }
  .over :global(.answer) { flex: 1; }
  .ms { padding: 0 1.5rem 1rem; color: var(--quiet); font-size: 1rem; }
  @keyframes up { from { transform: translateY(12%); opacity: 0; } }
  @media (max-width: 480px) { .stage { min-height: 34rem; border-radius: 1.1rem; } }
</style>
