<script>
  // The scan: a sample pack, the camera or a photo. All three go through the app's own code in the worker.
  import { onDestroy } from 'svelte'
  import { dots, look, next as fresh, photo, ready, start } from './engine.js'
  import { counted, hint, month, word } from './words.js'
  import Answer from './Answer.svelte'
  /** [round]: pack after pack for the whole box. [packs] are the samples for it, [old]: with the lists of one month ago. */
  let { pack, packs = [], round = false, old = false, upTo, tongue, done = () => {}, took } = $props()

  const t = (n, ...p) => word(tongue, n, ...p)
  let from = $state('rest'), now = $state.raw({ batch: '', exp: '', hint: null }), boxes = $state.raw([]), marks = $state.raw([]), said = $state.raw(null), trouble = $state(''), wide = $state(4), tall = $state(3), stillUrl = $state(''), ms = $state(0)
  let video = $state(), stream = null, turn = 0, count = $state(0), same = $state(false)

  function clear() { now = { batch: '', exp: '', hint: null }; boxes = []; marks = []; said = null; trouble = ''; ms = 0; count = 0; same = false }
  function stop() { turn++; stream?.getTracks().forEach((x) => x.stop()); stream = null }
  onDestroy(stop)
  async function begin(what) { stop(); clear(); from = what; await (round ? start(old) : fresh()); return ++turn }
  async function finish() { const n = count; stop(); await ready(); done(n) }

  /** One camera picture after the other until there is an answer. A warning stays until the person goes on. */
  async function watch(mine, grab) {
    const t0 = performance.now()
    while (mine === turn) {
      const image = grab()
      if (!image) { await new Promise((r) => setTimeout(r, 80)); continue }
      const w = image.width, h = image.height; let n
      try { n = await look(image, (b) => { if (mine === turn) { wide = w; tall = h; boxes = b } }) } catch (e) { trouble = e.message; return }
      if (mine !== turn) return
      if (n) { now = n; marks = n.marks; count = n.packs; same = n.again; if (round) onward(mine); else if (n.done) { said = n.done; ms = Math.round(performance.now() - t0); done(n.done); return } }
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
  export async function sample() {
    const mine = await begin('sample'); stillUrl = pack
    const img = new Image(); img.src = pack; await img.decode()
    watch(mine, () => dots(img, img.naturalWidth, img.naturalHeight))
  }
  async function camera() {
    const mine = await begin('camera')
    try { stream = await navigator.mediaDevices.getUserMedia({ audio: false, video: { facingMode: { ideal: 'environment' }, width: { ideal: 1280 }, height: { ideal: 960 } } }) }
    catch (e) { trouble = e.name === 'NotFoundError' ? 'No camera found here. Choose a photo, or scan the sample pack.' : 'The camera is not allowed. Allow it in the address bar, or choose a photo.'; from = 'rest'; return }
    if (mine !== turn) return stop()
    video.srcObject = stream; await video.play()
    watch(mine, () => (video?.videoWidth ? dots(video, video.videoWidth, video.videoHeight) : null))
  }
  async function file(e) {
    const f = e.currentTarget.files[0]; e.currentTarget.value = ''; if (!f) return
    const mine = await begin('photo'); let b
    try { b = await createImageBitmap(f, { imageOrientation: 'from-image' }) } catch { trouble = t('photo_bad'); return }
    if (stillUrl.startsWith('blob:')) URL.revokeObjectURL(stillUrl)
    stillUrl = URL.createObjectURL(f); const a = await photo(dots(b, b.width, b.height, 1600)); if (mine !== turn) return
    if (a.answer === 'UNREAD') trouble = a.hint ? t(hint(a.hint)) : t('photo_none'); else { said = a; ms = a.ms; done(a) }
  }
  function again() { stop(); clear(); from = 'rest'; fresh() }
  const points = (q) => q[0].map((x, i) => `${x},${q[1][i]}`).join(' ')
</script>

<div class="stage" data-from={from}>
  {#if said}<div class="over"><Answer {said} {upTo} {tongue} next={again} {took} /><p class="ms">Read and answered in {(ms / 1000).toFixed(1)} s, in this browser</p></div>{/if}
  <div class="view" hidden={!!said}>
    {#if from === 'camera'}<!-- svelte-ignore a11y_media_has_caption --><video bind:this={video} muted playsinline></video>
    {:else if from === 'photo' || (round && from === 'sample') ? stillUrl : pack || packs[0]}<img src={from === 'photo' || (round && from === 'sample') ? stillUrl : pack || packs[0]} alt="" class={{ dim: from === 'rest' }} />{/if}
    {#if from !== 'rest'}
      <svg viewBox="0 0 {wide} {tall}" preserveAspectRatio="xMidYMid meet" aria-hidden="true">
        {#each boxes as q}<line x1={q[0][3]} y1={q[1][3]} x2={q[0][2]} y2={q[1][2]} vector-effect="non-scaling-stroke" />{/each}
        {#each marks as q}<polygon points={points(q)} />{/each}
      </svg>
    {/if}
    <p class="upto">{t('list_of', month(upTo, tongue))}</p>
  </div>
  <div class="panel" hidden={!!said}>
    {#if from === 'rest'}
      <div class="ways">
        {#if round && packs.length}<button class="go wide" onclick={samples}>Show these {packs.length} packs</button>{:else if pack}<button class="go wide" onclick={sample}>Scan this pack</button>{/if}
        <button class={{ wide: round }} onclick={camera}>Use my camera</button>
        {#if !round}<label class="button"><input type="file" accept="image/*" class="hidden" onchange={file} />{t('choose_photo')}</label>{/if}
      </div>
      {#if trouble}<p class="trouble" role="alert">{trouble}</p>{/if}
      <p class="stay">Pictures stay in this page. Nothing is sent or saved.</p>
    {:else}
      <p class="lead" aria-live="polite">{trouble || (round && now.done ? t(same ? 'round_same' : 'round_next') : now.batch && !now.hint ? t('reading') : from === 'photo' ? t('reading') : t(hint(now.hint)))}</p>
      {#if round}<p class="count" aria-live="polite">{counted(tongue, 'packs', count)}</p>{/if}
      <div class="facts"><p><span>{t('batch')}</span><b class={{ none: !now.batch }}>{now.batch || t('not_yet')}</b></p><p><span>{t('expiry')}</span><b class={{ none: !now.exp }}>{now.exp ? month(now.exp, tongue) : t('not_yet')}</b></p></div>
      <div class="row"><button onclick={again}>{t('back')}</button>{#if round}<button class="go" disabled={!count} onclick={finish}>{t('ready')}</button>{/if}</div>
    {/if}
  </div>
</div>

<style>
  .stage { position: relative; display: flex; flex-direction: column; width: 100%; max-width: 27rem; min-height: 40rem; margin: 0 auto; border-radius: 1.6rem; overflow: hidden; background: var(--night); color: var(--night-ink); }
  .view { position: relative; flex: 1; min-height: 20rem; }
  img, video, svg { position: absolute; inset: 0; width: 100%; height: 100%; object-fit: contain; }
  .dim { opacity: 0.55; }
  line { stroke: #fff; stroke-width: 3; }
  polygon { fill: rgb(77 124 255 / 0.4); }
  .upto { position: absolute; top: 0.9rem; left: 0.9rem; padding: 0.35rem 0.9rem; border-radius: 1.5rem; background: rgb(14 23 38 / 0.85); font-size: 1rem; }
  .panel { padding: 1.1rem 1.25rem 1.25rem; }
  .ways { display: grid; grid-template-columns: 1fr 1fr; gap: 0.6rem; }
  .wide { grid-column: 1 / -1; }
  .panel button, .panel .button { background: var(--night-soft); color: var(--night-ink); }
  .panel .go { background: #a9bcff; color: var(--ink); }
  .button:focus-within { outline: 3px solid #a9bcff; outline-offset: 3px; }
  .lead { min-height: 2rem; font-size: 1.4rem; line-height: 1.2; font-weight: 600; }
  .facts { display: grid; grid-template-columns: 1fr 1fr; gap: 1rem; margin: 0.6rem 0 1rem; }
  .facts span { display: block; color: var(--night-quiet); font-size: 1rem; }
  .facts b { font-size: 1.3rem; font-weight: 600; overflow-wrap: anywhere; }
  .facts .none { color: var(--night-quiet); font-size: 1.05rem; font-weight: 400; }
  .count { margin-top: 0.4rem; font-size: 2.2rem; line-height: 1.1; font-weight: 800; }
  .stay { margin-top: 0.8rem; color: var(--night-quiet); font-size: 1rem; }
  .trouble { margin-top: 0.8rem; font-weight: 600; }
  [hidden] { display: none; }
  .over { flex: 1; display: flex; flex-direction: column; background: var(--paper); color: var(--ink); animation: up 0.18s ease-out; }
  .over :global(.answer) { flex: 1; }
  .ms { padding: 0 1.5rem 1rem; color: var(--quiet); font-size: 1rem; }
  @keyframes up { from { transform: translateY(12%); opacity: 0; } }
  @media (max-width: 480px) { .stage { min-height: 34rem; border-radius: 1.1rem; } }
</style>
