<script>
  import { call, keyring, listen, month } from './api.js'
  import Band from './Band.svelte'
  import Line from './Line.svelte'

  let me = $state(null), typed = $state(''), error = $state(''), live = $state(false)
  let review = $state([]), confirmed = $state([]), recall = $state(null), list = $state(''), result = $state(null), picked = $state(null)
  let asking = false, again = false, stop = () => {}

  /** Asks for everything this key may see. A change that comes meanwhile is asked for right after. */
  async function look() {
    if (asking) return void (again = true)
    asking = true
    do {
      again = false
      try {
        const [r, c, all, h] = await Promise.all([me.role === 'supplier' ? { items: [] } : call('/matches?state=review&limit=200'), call('/matches?state=confirmed&limit=200'), call('/recall'), call('/health')])
        review = r.items; confirmed = c.items; recall = all; list = h.list; error = ''
      } catch (e) {
        error = e.message
        if (e.status === 401) leave()
      }
    } while (again)
    asking = false
  }
  async function enter(k) {
    error = ''
    keyring.set(k.trim())
    try {
      me = await call('/me')
      stop = listen(look, (on) => (live = on))
    } catch (e) {
      keyring.set('')
      error = e.message
    }
  }
  function leave() {
    stop()
    keyring.set('')
    me = null; typed = ''; result = null; picked = null
  }
  async function send(e) {
    const file = e.currentTarget.files[0]
    e.currentTarget.value = ''
    if (!file) return
    result = null; error = ''
    try { result = await call('/stock/upload', file, 'text/csv') } catch (x) { error = x.message }
  }
  if (keyring.get()) enter(keyring.get())

  const shown = $derived(picked ? confirmed.filter((m) => m.listed.batch === picked) : confirmed)
  const title = { inspector: 'Inspector', shop: 'Shop', supplier: 'Supplier' }
</script>

{#if !me}
  <main class="door">
    <form onsubmit={(e) => { e.preventDefault(); enter(typed) }}>
      <h1>DrugSafe recall board</h1>
      <label for="key">Your key</label>
      <input id="key" type="password" autocomplete="off" spellcheck="false" bind:value={typed} required />
      <button class="main">Open</button>
      <p class="error" role="alert">{error}</p>
    </form>
  </main>
{:else}
  <header class="top">
    <b>DrugSafe</b>
    <span>{title[me.role]}: {me.name}{me.made_up ? ' (made up)' : ''}</span>
    <span class="grow"></span>
    <span>Official lists to {month(list)}</span>
    <span class="live" class:on={live}>{live ? 'Live' : 'Not live, trying again'}</span>
    <button onclick={leave}>Leave</button>
  </header>
  <main class="board">
    <section class="map" aria-labelledby="recalls">
      <h2 id="recalls">Recalls</h2>
      {#if recall}
        <p class="under">{me.role === 'shop' ? 'Your own stock.' : `From ${recall.total.shops} ${recall.total.shops === 1 ? 'shop' : 'shops'} that reported. Other shops are not counted.`}</p>
        {#if recall.total.overdue}<p class="overdue">{recall.total.overdue} past the time limit</p>{/if}
        <ul>
          {#each recall.batches as b (b.batch + b.month)}
            <li>
              <button class="batch" aria-pressed={picked === b.batch} onclick={() => (picked = picked === b.batch ? null : b.batch)}>
                <span class="code">{b.batch}</span><span class="what">{b.brand || b.product}</span><span class="shops">{b.shops} {b.shops === 1 ? 'shop' : 'shops'}</span>
              </button>
              <Band row={b} />
            </li>
          {:else}<li class="none">No listed batch reported yet.</li>{/each}
        </ul>
      {/if}
      {#if me.role === 'shop'}
        <label class="file">Check a stock file<input type="file" accept=".csv,text/csv" onchange={send} /></label>
        <p aria-live="polite" class="under">{#if result}{result.lines} lines checked: {result.match} listed, {result.near} to look at.{/if}</p>
      {/if}
      <p class="error" role="alert">{error}</p>
    </section>
    <section class="lines">
      {#if me.role !== 'supplier'}
        <h2>To decide{review.length ? `, ${review.length}` : ''}</h2>
        {#each review as m (m.alert + m.stock)}<Line {m} role={me.role} done={look} />{:else}<p class="none">Nothing to decide.</p>{/each}
      {/if}
      <h2>Listed batches{picked ? `: ${picked}` : ''}</h2>
      {#each shown as m (m.alert + m.stock)}<Line {m} role={me.role} done={look} />{:else}<p class="none">None yet.</p>{/each}
    </section>
  </main>
{/if}
