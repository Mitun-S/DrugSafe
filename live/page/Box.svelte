<script>
  // The medicine box: what to do with each pack. It lives in this page only and is gone when the page is closed.
  import { box, card, drop, edit, forShop } from './engine.js'
  import { counted, month, warn, word } from './words.js'
  import Listen from './Listen.svelte'
  import { onMount } from 'svelte'
  let { old = false, upTo, tongue, more, took, show = '' } = $props()
  onMount(async () => { if (show === 'card') note = { name: 'card', ...(await card()) } })
  const t = (n, ...p) => word(tongue, n, ...p)
  let child = $state(''), turn = $state(0), note = $state.raw(null), change = $state(null), wrong = $state('')
  const groups = { NO: ['do_not', ''], ASK: ['ask_first', 'ask_do'], NOTHING: ['nothing_found', 'nothing_limit'] }
  let all = $state.raw([])
  $effect(() => { turn; box(old, child).then((a) => (all = a)) })
  const fresh = $derived(all.filter((c) => c.warnings.some((w) => w.danger === 'FAILED' && w.row.month === upTo && !old)).length)
  const has = (c, d) => c.warnings.find((w) => w.danger === d)
  /** A pack that nobody should take shows only why. The same warning about several other packs is one line. */
  const shown = (c) => [...c.warnings.filter((w) => c.todo !== 'NO' || ['FAILED', 'EXPIRED', 'BANNED'].includes(w.danger)).reduce((m, w) => { const k = `${w.danger} ${w.what}`; return m.set(k, [...(m.get(k) ?? []), w]) }, new Map()).values()]
  const inside = (c) => c.parts[tongue] || c.parts.en
  const until = (c) => (c.exp ? `, ${t('expiry').toLowerCase()} ${month(c.exp, tongue)}` : '')
  const facts = (c) => `${t('batch')} ${c.batch}${until(c)}`
  const unread = (c) => (!c.parts.en ? t('parts_not_read') : c.whole ? '' : t('parts_maybe_more'))
  const aloud = (c) => [t(groups[c.todo][0]), c.name, inside(c), facts(c), ...shown(c).map((g) => warn(tongue, g)), unread(c)].filter(Boolean).join('. ')
  async function remove(id) { await drop(id); change = null; turn++ }
  async function save(e) { e.preventDefault(); const c = change; wrong = (await edit(c.id, c.name, c.batch, c.exp, c.parts)) ?? ''; if (!wrong) { change = null; turn++ } }
  const open = (c) => { wrong = ''; note = null; change = { id: c.id, name: c.own, batch: c.batch, exp: c.exp ? c.exp.slice(5) + '/' + c.exp.slice(0, 4) : '', parts: c.written } }
</script>

  <section class="box" aria-live="polite">
    <p class="small">{t('mine_checked', month(upTo, tongue))}</p>
    {#if fresh}<p class="new">{counted(tongue, 'on_new', fresh, month(upTo, tongue))}</p>{/if}
    {#if !child && all.some((c) => has(c, 'CHILD'))}
      <div class="ask"><p>{t('child_ask')}</p><div class="row"><button class="go" onclick={() => (child = 'true')}>{t('yes')}</button><button onclick={() => (child = 'false')}>{t('no')}</button></div></div>
    {/if}
    {#each Object.entries(groups) as [todo, [name, hint]]}{@const some = all.filter((c) => c.todo === todo)}
      {#if some.length}
        <div class="head"><h2>{t(name)} <span>{some.length}</span></h2>{#if hint}<p>{t(hint)}</p>{/if}</div>
        {#each some as c (c.id)}
          <article class={todo} data-todo={todo} data-batch={c.batch}>
            {#if change?.id === c.id}
              <form onsubmit={save} oninput={() => (wrong = '')}>
                <label>{t('name_it')}<input bind:value={change.name} maxlength="60" autocomplete="off" /></label>
                <label>{t('batch')}<input bind:value={change.batch} maxlength="40" autocomplete="off" /></label>
                <label>{t('expiry')}<input bind:value={change.exp} maxlength="20" placeholder={t('type_like')} autocomplete="off" /></label>
                <label>{t('parts')}<input bind:value={change.parts} maxlength="200" autocomplete="off" /></label>
                {#if wrong}<p role="alert"><strong>{t(wrong)}</strong></p>{/if}
                <p>{t('edit_stays')}</p>
                <div class="row"><button>{t('save')}</button><button type="button" onclick={() => (change = null)}>{t('back')}</button><button type="button" onclick={() => remove(c.id)}>{t('remove')}</button></div>
              </form>
            {:else}
              <h3>{c.name}</h3>
              {#if inside(c) && inside(c) !== c.name}<p>{inside(c)}</p>{/if}
              <p>{t('batch')} <span class="one">{c.batch}</span>{until(c)}</p>
              {#each shown(c) as g}<p class="why">{warn(tongue, g)}<a href={g[0].link} target="_blank" rel="noreferrer">{g[0].source}</a></p>{/each}
              {#if unread(c)}<p>{unread(c)}</p>{/if}
              <div class="row">
                {#if has(c, 'FAILED')}{#if took}<button onclick={() => took(has(c, 'FAILED').row)}>{t('took_it')}</button>{/if}<button onclick={async () => (note = { name: 'shop_card', ...(await forShop(c.id)) })}>{t('shop_card')}</button>
                {:else if has(c, 'EXPIRED')}<button onclick={() => (note = { name: 'throw_away', say: ['throw_1', 'throw_2', 'throw_3', 'throw_4'] })}>{t('throw_away')}</button>{/if}
                <button class="plain" onclick={() => open(c)}>{t('edit')}</button><Listen {tongue} text={aloud(c)} />
              </div>
            {/if}
          </article>
        {/each}
      {/if}
    {/each}
    <div class="row">{#if all.some((c) => c.todo !== 'NOTHING')}<button onclick={async () => (note = { name: 'card', ...(await card()) })}>{t('card')}</button>{/if}{#if more}<button onclick={more}>{t('box_more')}</button>{/if}</div>
    {#if child}<button class="change" onclick={() => (child = child === 'true' ? 'false' : 'true')}>{t(child === 'true' ? 'child_yes' : 'child_no')}</button>{/if}
    {#if note}
      <div class="note"><h2>{t(note.name)}</h2>
        {#if note.say}{#each note.say as s}<p>{t(s)}</p>{/each}<p class="small">{t('from_pages', t('throw_from'))}</p>
        {:else}<dl>{#each note.lines as [k, v]}<div><dt>{k}</dt>{#each v as l}<dd>{l}</dd>{/each}</div>{/each}</dl>{#each note.from ?? [] as f}<p class="small from">{f}</p>{/each}{/if}
        <button onclick={() => (note = null)}>{t('back')}</button></div>
    {/if}
  </section>

<style>
  .box { display: grid; grid-template-columns: minmax(0, 1fr); gap: 0.8rem; }
  .new { padding: 0.9rem 1.1rem; border: 3px solid var(--listed); border-radius: 1rem; font-size: min(1.35rem, 10vw); line-height: 1.2; font-weight: 700; }
  .ask { display: grid; gap: 0.7rem; padding: 1rem min(1.1rem, 5vw); border-radius: 1rem; background: var(--soft); font-size: min(1.25rem, 9.5vw); font-weight: 600; }
  .ask button:not(.go) { background: #fff; }
  .head { margin-top: 0.5rem; }
  .head span { color: var(--quiet); font-weight: 500; }
  article { display: grid; gap: 0.35rem; padding: 1rem min(1.1rem, 5vw) 0.8rem; border-radius: 1rem; background: var(--soft); overflow-wrap: anywhere; }
  article p { font-size: min(1.125rem, 8.8vw); }
  h3 { margin: 0; font-size: min(1.3rem, 10vw); line-height: 1.2; }
  .why { font-weight: 600; }
  .why a { display: block; color: inherit; font-size: 1rem; font-weight: 400; }
  .NO { background: var(--listed); color: #fff; }
  .ASK { background: var(--again); }
  article .row { align-items: center; margin-top: 0.3rem; }
  article button, article :global(.listen) { min-height: 2.75rem; background: rgb(255 255 255 / 0.92); color: var(--ink); }
  article :global(.listen) { width: 2.75rem; margin-left: auto; }
  article .plain { padding-inline: 0.3rem; background: none; color: inherit; text-decoration: underline; text-underline-offset: 0.2em; }
  form { display: grid; gap: 0.7rem; }
  form input { color: var(--ink); }
  .NO :focus-visible { outline-color: #fff; }
  .change { justify-content: flex-start; padding-inline: 0; background: none; color: var(--action); text-align: left; }
  .note { display: grid; gap: 0.8rem; padding: 1.25rem; border: 2px solid var(--ink); border-radius: 1rem; }
  .from { overflow-wrap: anywhere; }
  dl { display: grid; gap: 0.7rem; }
  dt { font-weight: 700; }
  dd { overflow-wrap: anywhere; }
</style>
