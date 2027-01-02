<script>
  // A prescription. The person reads the handwriting, line by line, and the page helps. Nothing is chosen without a click, nothing is saved.
  import { asks, dots, names, sheet } from './engine.js'
  import { own as say } from './text.js'
  import { warn, word } from './words.js'
  import Listen from './Listen.svelte'
  let { sample, tongue } = $props()
  const t = (n, ...p) => word(tongue, n, ...p)
  let own = $state(''), size = $state.raw([1, 1]), spots = $state.raw(null), reading = $state(false), trouble = $state(''), lines = $state.raw([]), change = $state(null), some = $state.raw([]), told = $state.raw(null), card = $state(false)
  const shown = $derived(own || sample)
  const rest = $derived((spots ?? []).filter((s) => !lines.some((l) => l.spot === s)))
  async function read(open) {
    reading = true; trouble = ''; spots = null; lines = []; told = null; change = null; card = false
    try { const b = await open(); size = [b.naturalWidth || b.width, b.naturalHeight || b.height]; spots = await sheet(dots(b, ...size, 1700)); if (!spots.length) trouble = t('p_none') } catch { trouble = t('photo_bad') }
    reading = false
  }
  async function file(e) { const f = e.currentTarget.files[0]; e.currentTarget.value = ''; if (!f) return; if (own) URL.revokeObjectURL(own); own = URL.createObjectURL(f); read(() => createImageBitmap(f, { imageOrientation: 'from-image' })) }
  const made = () => { own = ''; read(async () => { const i = new Image(); i.src = sample; await i.decode(); return i }) }
  const open = (spot, at = null, was = {}) => { change = { at, spot, name: was.name ?? '', dose: was.dose ?? '' }; help() }
  async function help() { some = await names(change.name) }
  async function put(all) { lines = all; change = null; card = false; told = all.length ? await asks(all.map(({ name, dose, unread }) => ({ name, dose, unread }))) : null }
  const keep = (line) => put(change?.at != null ? lines.map((l, i) => (i === change.at ? { ...line, spot: l.spot } : l)) : [...lines, line])
  const save = (e) => { e.preventDefault(); keep({ name: change.name.trim(), dose: change.dose.trim(), unread: false, spot: change.spot }) }
  const take = (n) => { change.name = n[0].toUpperCase() + n.slice(1) + change.name.replace(/^[a-z]+/i, ''); help() }
  const groups = (w) => [...w.reduce((m, x) => m.set(x.danger + x.what, [...(m.get(x.danger + x.what) ?? []), x]), new Map()).values()]
  const has = { NONE: 'p_not_in', SAME: 'p_same', STRENGTH: 'p_strength', COMPARE: 'p_compare' }
  const all = (l) => l.unread ? [t('p_unread')] : [l.dose && `${l.dose}: ${l.doses.length ? t(l.official ? 'p_means' : 'p_usual', l.doses.map((d) => t(d)).join(', ')) : t('p_no_dose')}`, !l.known && t('p_unknown'), l.alike.length && t('p_alike', l.alike.join(', ')), ...groups(l.warnings).map((g) => warn(tongue, g)), t(has[l.have], l.pack)].filter(Boolean)
</script>

{#snippet cut(s)}<svg role="img" aria-label={t('p_line')} viewBox="{s.left * size[0]} {s.top * size[1]} {(s.right - s.left) * size[0]} {(s.bottom - s.top) * size[1]}"><image href={shown} width={size[0]} height={size[1]} /></svg>{/snippet}

<div class="paper">
  {#if card && told}
    <section class="note"><h2>{t('card')}</h2>{#each told.card as [name, l]}<h3>{name}</h3>{#each l as s}<p>{s}</p>{/each}{/each}<p class="small">{told.from}</p><button onclick={() => (card = false)}>{t('back')}</button></section>
  {:else if change}
    <form onsubmit={save}>
      {#if change.spot}{@render cut(change.spot)}{/if}
      <label>{t('p_name')}<input bind:value={change.name} oninput={help} maxlength="80" autocomplete="off" /></label>
      {#if some.length}<div class="row">{#each some as n}<button type="button" onclick={() => take(n.en)}>{n[tongue] || n.en}</button>{/each}</div>{/if}
      <label>{t('p_when')}<input bind:value={change.dose} maxlength="40" placeholder={t('p_like')} autocomplete="off" /></label>
      <div class="row"><button class="go" disabled={!change.name.trim()}>{t('save')}</button><button type="button" onclick={() => keep({ name: '', dose: '', unread: true, spot: change.spot })}>{t('p_cannot')}</button>{#if change.at != null}<button type="button" onclick={() => put(lines.filter((_, i) => i !== change.at))}>{t('remove')}</button>{/if}<button type="button" onclick={() => (change = null)}>{t('back')}</button></div>
    </form>
  {:else}
    {#if reading}<p class="lead" role="status">{t('p_looking')}</p>{/if}
    {#if trouble}<p class="lead" role="alert">{trouble}</p>{/if}
    {#each told?.lines ?? [] as l, i}
      <article class={{ look: l.unread || !l.known || l.alike.length || l.warnings.length || l.have === 'STRENGTH' || l.have === 'COMPARE' }}>
        {#if lines[i]?.spot}{@render cut(lines[i].spot)}{/if}
        {#if !l.unread}<h3>{l.name}</h3>{/if}
        {#each all(l) as s}<p class="why">{s}</p>{/each}
        <div class="row"><button class="plain" onclick={() => open(lines[i].spot, i, lines[i])}>{t('edit')}</button><Listen {tongue} text={[l.name, ...all(l)].filter(Boolean).join('. ')} /></div>
      </article>
    {/each}
    {#if told}<p><button class="go" onclick={() => (card = true)}>{t('card')}</button></p><p class="lead">{t('p_ask_all')}</p>{/if}
    {#if !spots && !reading}<img src={shown} alt={say(tongue, 'paper_alt')} /><p class="small">{say(tongue, 'paper_made')}</p>{/if}
    {#if rest.length}<p class="lead">{t('p_choose')}</p>{/if}
    {#each rest as s}
      <article>{@render cut(s)}<div class="row">{#each s.maybe as n}<button onclick={() => open(s, null, { name: n.en[0].toUpperCase() + n.en.slice(1) })}>{t('p_maybe', n[tongue] || n.en)}</button>{/each}<button onclick={() => open(s)}>{t('p_write')}</button><button class="plain" onclick={() => put([...lines, { name: '', dose: '', unread: true, spot: s }])}>{t('p_cannot')}</button></div></article>
    {/each}
    {#if !reading}<div class="row"><button class={{ go: !spots }} onclick={made}>{say(tongue, 'read_paper')}</button><label class="button"><input type="file" accept="image/*" class="hidden" onchange={file} />{t('choose_photo')}</label><button onclick={() => open(null)}>{t(spots ? 'p_more' : 'p_type')}</button></div>{/if}
    <p class="small">{t('p_limit')}</p>
  {/if}
</div>

<style>
  .paper, form, article { display: grid; grid-template-columns: minmax(0, 1fr); gap: 0.9rem; }
  img { display: block; width: 100%; max-height: 26rem; object-fit: contain; border-radius: 1rem; background: var(--soft); }
  svg { display: block; width: 100%; max-height: 9rem; border-radius: 0.7rem; background: #fff; }
  .lead { font-size: min(1.3rem, 6.7vw); font-weight: 600; }
  article { padding: min(1rem, 3vw); border-radius: 1rem; background: var(--soft); gap: 0.6rem; }
  .look { background: var(--again); }
  h3 { font-size: 1.3rem; overflow-wrap: anywhere; }
  .why { font-size: min(1.1rem, 6.7vw); font-weight: 600; overflow-wrap: anywhere; }
  .note h3 { margin-top: 1rem; }
  .button:focus-within { outline: 3px solid var(--action); outline-offset: 3px; }
</style>
