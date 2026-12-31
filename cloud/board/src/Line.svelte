<script>
  import { call, marked, month } from './api.js'
  let { m, role, done } = $props()
  let error = $state(''), busy = $state(false), text = $state(''), checked = $state(null), packs = $state(null), copied = $state(false)
  const at = $derived(`/matches/${m.alert}/${m.stock}`)
  const fields = $derived([
    ['Batch', m.batch, m.listed.batch, m.evidence.batch],
    ['Expiry', month(m.exp), month(m.listed.exp), m.evidence.exp],
    ['Medicine', m.name || 'not given', m.listed.brand || m.listed.product, m.evidence.name],
    ['Maker', m.maker || 'not given', m.listed.maker, m.evidence.maker],
  ])
  const says = { same: 'same', alike: 'letters look alike', 'one letter': 'one letter differs', 'two letters': 'two letters differ', different: 'differs', missing: 'not given' }
  const next = $derived(m.clock?.next)
  const mine = $derived(next && (role === 'shop' ? next === 'aside' : role === 'supplier' && next !== 'aside'))
  const most = $derived(next === 'aside' ? m.held : next === 'returned' ? m.steps.aside?.quantity : m.steps.returned?.quantity)
  const words = { aside: 'Set aside', returned: 'Mark returned', destroyed: 'Mark destroyed' }
  const waits = { aside: 'Waiting for the shop to set the packs aside', returned: 'Waiting for the supplier to take them back', destroyed: 'Waiting for the supplier to destroy them' }

  async function act(f) {
    if (busy) return
    busy = true
    error = ''
    try { await f() } catch (e) { error = e.message }
    busy = false
  }
  const decide = (decision) => act(async () => { await call(at + '/decision', { decision }); done() })
  const step = () => act(async () => { await call(at + '/step', { step: next, quantity: Number(packs ?? most) }); packs = null; done() })
  const note = () => act(async () => { text = (await call(at + '/note')).text; checked = { ok: true, wrong: [] } })
  const check = () => act(async () => { checked = await call(at + '/note/check', { text }) })
  const copy = () => act(async () => { checked = await call(at + '/note/check', { text }); if (checked.ok) { await navigator.clipboard.writeText(text); copied = true } })
  const when = (t) => new Date(t).toLocaleString('en-IN', { day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' })
</script>

<article class:late={m.clock?.overdue} class:open={m.state === 'review'}>
  <header>
    <h3>{m.name || m.batch}</h3>
    <p>{m.shop}{m.made_up ? ' (made up)' : ''}, {m.held} packs{m.supplier ? `, from ${m.supplier}` : ''}</p>
  </header>

  <table>
    <thead><tr><th></th><th>On the pack</th><th>On the official list</th><th></th></tr></thead>
    <tbody>
      {#each fields as [label, pack, list, state]}
        <tr>
          <th scope="row">{label}</th>
          {#if label === 'Batch'}
            <td class="code">{#each marked(pack, list) as c}<span class:other={c.other}>{c.letter}</span>{/each}</td>
            <td class="code">{#each marked(list, pack) as c}<span class:other={c.other}>{c.letter}</span>{/each}</td>
          {:else}<td>{pack}</td><td>{list}</td>{/if}
          <td class="says" class:off={state !== 'same'}>{says[state]}</td>
        </tr>
      {/each}
    </tbody>
  </table>
  <p class="reason">Reason on the list: {m.listed.reason || 'not given'}, {month(m.listed.months.at(-1))}</p>

  {#if m.state === 'review'}
    <div class="do">
      <button class="main" disabled={busy} onclick={() => decide('confirmed')}>Same batch</button>
      <button disabled={busy} onclick={() => decide('rejected')}>Another batch</button>
    </div>
  {:else if m.state === 'confirmed'}
    <ol class="steps">
      {#each [['aside', 'Set aside'], ['returned', 'Returned'], ['destroyed', 'Destroyed']] as [k, word]}
        <li class:went={m.steps[k]}>{word}{#if m.steps[k]}<b>{m.steps[k].quantity}</b><small>{when(m.steps[k].at)}</small>{/if}</li>
      {/each}
    </ol>
    {#if next && !mine}<p class="wait">{waits[next]}{#if m.clock.due}, {m.clock.overdue ? 'was due' : 'due'} {when(m.clock.due)}{/if}</p>{/if}
    <div class="do">
      {#if mine}
        <label>Packs <input type="number" min="1" max={most} value={packs ?? most} oninput={(e) => (packs = e.currentTarget.value)} /></label>
        <button class="main" disabled={busy} onclick={step}>{words[next]}</button>
      {/if}
      {#if role !== 'supplier' && !text}<button disabled={busy} onclick={note}>Write a note to the supplier</button>{/if}
    </div>
    {#if text}
      <div class="note">
        <textarea rows="11" bind:value={text} oninput={() => { checked = null; copied = false }} aria-label="Note to the supplier"></textarea>
        {#if checked && !checked.ok}<ul class="wrong">{#each checked.wrong as w}<li>{w}</li>{/each}</ul>{/if}
        <div class="do"><button class="main" disabled={busy} onclick={copy}>{copied ? 'Copied' : 'Check and copy'}</button><button disabled={busy} onclick={check}>Check</button><button onclick={() => (text = '')}>Close</button></div>
      </div>
    {/if}
  {/if}
  <p class="error" role="alert">{error}</p>
</article>
