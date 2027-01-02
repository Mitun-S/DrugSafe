<script>
  // One photo of a pharmacy bill. Nothing goes into the box before a person has ticked it.
  import { bill, dots, keep } from './engine.js'
  import { own as say } from './text.js'
  import { counted, month, word } from './words.js'
  let { sample, tongue, added } = $props()
  const t = (n, ...p) => word(tongue, n, ...p)
  let lines = $state(null), reading = $state(false), trouble = $state(''), own = $state('')
  const shown = $derived(own || sample)
  const chosen = $derived((lines ?? []).flatMap((l, i) => (l.take ? [i] : [])))
  async function read(open) {
    reading = true; trouble = ''; lines = null
    try { const b = await open(); const got = await bill(dots(b, b.naturalWidth || b.width, b.naturalHeight || b.height, 1700)); if (got.length) lines = got.map((l) => ({ ...l, take: l.sure, batchless: !/[a-z0-9]/i.test(l.batch) })); else trouble = t('bill_none') }
    catch { trouble = t('photo_bad') }
    reading = false
  }
  async function file(e) { const f = e.currentTarget.files[0]; e.currentTarget.value = ''; if (!f) return; if (own) URL.revokeObjectURL(own); own = URL.createObjectURL(f); read(() => createImageBitmap(f, { imageOrientation: 'from-image' })) }
  const made = () => { own = ''; read(async () => { const i = new Image(); i.src = sample; await i.decode(); return i }) }
</script>

<div class="bill">
  <img src={shown} alt={say(tongue, 'bill_alt')} />
  <p class="small">{t('bill_made')}</p>
  {#if reading}<p class="lead" role="status">{t('reading')}</p>
  {:else if lines}
    <p class="lead">{t('bill_compare_all')}</p>
    <ul>{#each lines as l}<li class={{ look: !l.sure && !l.take }}><label><input type="checkbox" bind:checked={l.take} disabled={l.batchless} /><span><strong>{l.name || t('no_name')}</strong>{t('batch')} {l.batch || t('not_read')}, {t('expiry').toLowerCase()} {l.exp ? month(l.exp, tongue) : t('not_read')}{#if !l.sure && !l.take}<b>{t('bill_compare')}</b>{/if}</span></label></li>{/each}</ul>
    <button class="go" disabled={!chosen.length} onclick={async () => added(await keep(chosen))}>{counted(tongue, 'bill_add', chosen.length)}</button>
  {/if}
  {#if trouble}<p class="lead" role="alert">{trouble}</p>{/if}
  {#if !reading}<div class="row"><button class={{ go: !lines }} onclick={made}>{say(tongue, 'read_bill')}</button><label class="button"><input type="file" accept="image/*" class="hidden" onchange={file} />{t('choose_photo')}</label></div>{/if}
</div>

<style>
  .bill { display: grid; grid-template-columns: minmax(0, 1fr); gap: 0.9rem; }
  img { display: block; width: 100%; max-height: 24rem; object-fit: contain; border-radius: 1rem; background: var(--soft); }
  .lead { font-size: 1.3rem; font-weight: 600; }
  li { border-radius: 0.9rem; background: var(--soft); }
  li + li { margin-top: 0.5rem; }
  .look { background: var(--again); }
  li label { display: grid; grid-template-columns: auto minmax(0, 1fr); gap: min(0.9rem, 3vw); align-items: center; min-height: 3.5rem; padding: 0.7rem min(1rem, 3vw); font-weight: 400; cursor: pointer; }
  li input { width: 1.5rem; min-width: 0; min-height: 1.5rem; padding: 0; accent-color: var(--action); }
  li strong, li b { display: block; }
  .button:focus-within { outline: 3px solid var(--action); outline-offset: 3px; }
</style>
