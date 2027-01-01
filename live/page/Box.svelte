<script>
  // The medicine box: what to do with each pack. It lives in this page only and is gone when the page is closed.
  import { box, card, drop, forShop } from './engine.js'
  import { counted, month, warn, word } from './words.js'
  let { old = false, upTo, tongue, more } = $props()
  const t = (n, ...p) => word(tongue, n, ...p)
  let child = $state(''), turn = $state(0), note = $state.raw(null)
  const groups = { NO: ['do_not', ''], ASK: ['ask_first', 'ask_do'], NOTHING: ['nothing_found', 'nothing_limit'] }
  let all = $state.raw([])
  $effect(() => { turn; box(old, child).then((a) => (all = a)) })
  const fresh = $derived(all.filter((c) => c.warnings.some((w) => w.danger === 'FAILED' && w.row.month === upTo && !old)).length)
  /** A pack that nobody should take shows only why. */
  const shown = (c) => [...c.warnings.filter((w) => c.todo !== 'NO' || ['FAILED', 'EXPIRED', 'BANNED'].includes(w.danger)).reduce((m, w) => { const k = `${w.danger} ${w.what}`; return m.set(k, [...(m.get(k) ?? []), w]) }, new Map()).values()]
  async function remove(c) { await drop(c.id); turn++ }
</script>

  <section class="box" aria-live="polite">
    <p class="small">{t('mine_checked', month(upTo, tongue))}</p>
    {#if fresh}<p class="new">{counted(tongue, 'on_new', fresh, month(upTo, tongue))}</p>{/if}
    {#if !child && all.some((c) => c.warnings.some((w) => w.danger === 'CHILD'))}
      <div class="ask"><p>{t('child_ask')}</p><div class="row"><button class="go" onclick={() => (child = 'true')}>{t('yes')}</button><button onclick={() => (child = 'false')}>{t('no')}</button></div></div>
    {/if}
    {#each Object.entries(groups) as [todo, [name, hint]]}{@const some = all.filter((c) => c.todo === todo)}
      {#if some.length}
        <div class="head"><h2>{t(name)} <span>{some.length}</span></h2>{#if hint}<p>{t(hint)}</p>{/if}</div>
        {#each some as c (c.id)}
          <article class={todo} data-todo={todo} data-batch={c.batch}>
            <h3>{c.name}</h3>
            <p>{t('batch')} {c.batch}{c.exp ? `, ${t('expiry').toLowerCase()} ${month(c.exp, tongue)}` : ''}</p>
            {#each shown(c) as g}<p class="why">{warn(tongue, g)}<a href={g[0].link} target="_blank" rel="noreferrer">{g[0].source}</a></p>{/each}
            {#if !c.parts.en}<p>{t('parts_not_read')}</p>{/if}
            <div class="row">{#if c.warnings.some((w) => w.danger === 'FAILED')}<button onclick={async () => (note = { name: 'shop_card', ...(await forShop(c.id)) })}>{t('shop_card')}</button>{/if}<button class="plain" onclick={() => remove(c)}>{t('remove')}</button></div>
          </article>
        {/each}
      {/if}
    {/each}
    <div class="row">{#if all.some((c) => c.todo !== 'NOTHING')}<button onclick={async () => (note = { name: 'card', ...(await card()) })}>{t('card')}</button>{/if}{#if more}<button onclick={more}>{t('box_more')}</button>{/if}</div>
    {#if note}
      <div class="note"><h2>{t(note.name)}</h2><dl>{#each note.lines as [k, v]}<div><dt>{k}</dt>{#each v as l}<dd>{l}</dd>{/each}</div>{/each}</dl><button onclick={() => (note = null)}>{t('back')}</button></div>
    {/if}
  </section>

<style>
  .box { display: grid; gap: 0.8rem; }
  .new { padding: 0.9rem 1.1rem; border: 3px solid var(--listed); border-radius: 1rem; font-size: 1.35rem; line-height: 1.2; font-weight: 700; }
  .ask { display: grid; gap: 0.7rem; padding: 1rem 1.1rem; border-radius: 1rem; background: var(--soft); font-size: 1.25rem; font-weight: 600; }
  .ask button:not(.go) { background: #fff; }
  .head { margin-top: 0.5rem; }
  .head span { color: var(--quiet); font-weight: 500; }
  article { display: grid; gap: 0.35rem; padding: 1rem 1.1rem 0.8rem; border-radius: 1rem; background: var(--soft); overflow-wrap: anywhere; }
  h3 { margin: 0; font-size: 1.3rem; line-height: 1.2; }
  .why { font-weight: 600; }
  .why a { display: block; color: inherit; font-size: 1rem; font-weight: 400; }
  .NO { background: var(--listed); color: #fff; }
  .ASK { background: var(--again); }
  article button { min-height: 2.75rem; background: rgb(255 255 255 / 0.92); color: var(--ink); }
  article .plain { padding-inline: 0; background: none; color: inherit; text-decoration: underline; text-underline-offset: 0.2em; }
  .NO :focus-visible { outline-color: #fff; }
  .note { display: grid; gap: 0.8rem; padding: 1.25rem; border: 2px solid var(--ink); border-radius: 1rem; }
  dl { display: grid; gap: 0.7rem; }
  dt { font-weight: 700; }
  dd { overflow-wrap: anywhere; }
</style>
