// The inspector board. Everything a shop typed is put on the page as text, never as HTML.
const $ = id => document.getElementById(id), HOUR = 36e5
let key = sessionStorage.getItem('key') ?? '', cases = [], review = []
const el = (tag, props = {}, ...kids) => { const e = Object.assign(document.createElement(tag), props); e.append(...kids.filter(k => k != null)); return e }

async function ask(path, body) {
  const r = await fetch(`/api/${path}`, { method: body ? 'POST' : 'GET', headers: { 'X-Key': key, 'Content-Type': 'application/json' }, body: body && JSON.stringify(body) }).catch(() => { throw new Error('No connection to the server.') })
  if (r.ok) return r.json()
  const p = await r.json().catch(() => ({ title: 'The server failed' }))
  throw Object.assign(new Error([p.title, p.detail].filter(Boolean).join('. ')), { status: r.status })
}
async function all(path) {
  const got = []
  for (let after = 0; after != null;) { const p = await ask(`${path}${path.includes('?') ? '&' : '?'}limit=200&after=${after}`); got.push(...p.items); after = p.next }
  return got
}
const span = ms => { const h = Math.floor(Math.abs(ms) / HOUR); return h < 1 ? 'under 1 hour' : h < 72 ? `${h} hour${h === 1 ? '' : 's'}` : `${Math.floor(h / 24)} days` }
const cut = s => s.length > 90 ? `${s.slice(0, 90).replace(/\s+\S*$/, '')} ...` : s
const many = (n, one, more) => `${n} ${n === 1 ? one : more}`

function due(c) {
  if (c.clock.stage === 'done') return c.clock.late.length ? 'Sent back, late' : 'Sent back in time'
  const left = new Date(c.clock.due) - Date.now(), what = c.clock.stage === 'stop' ? 'stop the sale' : 'send it back'
  return left < 0 ? `Late by ${span(left)} to ${what}` : `${span(left)} left to ${what}`
}
const over = c => c.clock.stage !== 'done' && new Date(c.clock.due) < Date.now()
function track(c) {
  const from = new Date(c.found_at), at = t => Math.min(100, Math.max(0, (new Date(t) - from) / HOUR / 72 * 100)), t = el('div', { className: 'track' })
  const fill = el('i'); fill.style.width = `${at(c.steps.back ?? Date.now())}%`; t.append(fill, el('b'))
  const names = { aside: 'Set aside', told: 'Supplier told', back: 'Sent back' }, said = []
  for (const k in names) if (c.steps[k]) { const dot = el('em', { title: `${names[k]} after ${span(new Date(c.steps[k]) - from)}` }); dot.style.left = `${at(c.steps[k])}%`; t.append(dot); said.push(`${names[k]} after ${span(new Date(c.steps[k]) - from)}`) }
  return el('div', {}, t, el('small', { textContent: said.join(', ') || 'No step marked yet' }))
}
const shop = c => el('p', {}, el('strong', { textContent: c.shop }), el('small', { textContent: [c.place, c.held == null ? '' : `holds ${c.held}`, c.supplier && `from ${c.supplier}`].filter(Boolean).join(', ') }))

/** Marks the characters that are not in the other code, in order. */
function differ(a, b) {
  const n = a.length, m = b.length, L = Array.from({ length: n + 1 }, () => new Uint8Array(m + 1)), out = el('code')
  for (let i = n - 1; i >= 0; i--) for (let j = m - 1; j >= 0; j--) L[i][j] = a[i] === b[j] ? L[i + 1][j + 1] + 1 : Math.max(L[i + 1][j], L[i][j + 1])
  for (let i = 0, j = 0; i < n;) if (j < m && a[i] === b[j]) { out.append(a[i++]); j++ } else if (j < m && L[i][j + 1] >= L[i + 1][j]) j++; else out.append(el('mark', { textContent: a[i++] }))
  return out
}
function draw() {
  const late = cases.filter(over), open = cases.filter(c => c.clock.stage !== 'done'), shops = new Set(late.map(c => c.shop)).size
  $('made').hidden = ![...cases, ...review].some(c => c.made_up)
  $('lead').textContent = late.length ? `${many(late.length, 'recall is', 'recalls are')} late in ${many(shops, 'shop', 'shops')}. ${open.length} open in total.` : open.length ? `${many(open.length, 'recall is', 'recalls are')} open, none late.` : 'No open recalls.'
  $('asks').hidden = !review.length
  $('review').replaceChildren(...review.map(c => {
    const say = (textContent, decision, className = '') => el('button', { textContent, className, onclick: async e => {
      for (const b of e.target.parentElement.children) b.disabled = true
      try { await ask(`matches/${c.id}/decision`, { decision }) } catch (x) { alert(x.message) }
      await load()
    } })
    return el('li', {}, el('div', {}, shop(c), el('p', {}, 'Pack: ', differ(c.batch, c.listed.batch), `, expiry ${c.exp || 'not read'}`)),
      el('div', {}, el('p', {}, 'Listed: ', differ(c.listed.batch, c.batch), `, expiry ${c.listed.exp || 'not given'}`), el('small', { textContent: `${c.listed.product}. ${c.listed.maker}` })),
      el('div', {}, say('Yes, the same', 'confirmed', 'main'), say('No', 'rejected')))
  }))
  const q = $('find').value.trim().toLowerCase(), rank = c => c.clock.stage === 'done' ? 9e15 : +new Date(c.clock.due)
  const seen = cases.filter(c => [c.shop, c.place, c.batch, c.supplier, c.listed.product, c.listed.maker].join(' ').toLowerCase().includes(q)).sort((a, b) => rank(a) - rank(b))
  $('cases').replaceChildren(...(seen.length ? seen.map(c => el('li', { className: over(c) ? 'over' : '' }, shop(c),
    el('div', {}, el('code', { textContent: c.listed.batch }), el('small', { textContent: `${cut(c.listed.product)}. ${cut(c.listed.reason)}` })), track(c), el('p', { className: 'due', textContent: due(c) })))
    : [el('li', { textContent: q ? 'Nothing matches that search.' : 'No shop has shared a listed batch yet.' })]))
  const by = Map.groupBy(cases, c => c.listed.id), twice = [...by.values()].map(g => [g, new Set(g.map(c => c.shop))]).filter(([, s]) => s.size > 1).sort((a, b) => b[1].size - a[1].size)
  $('same').hidden = !twice.length
  $('batches').replaceChildren(...twice.map(([g, s]) => el('li', {}, el('code', { textContent: g[0].listed.batch }), ` in ${s.size} shops: ${[...s].join(', ')}`)))
}
async function load() {
  try {
    [cases, review] = await Promise.all([all('cases'), all('matches?status=review')]); draw()
    const l = await ask('log/check'); $('log').className = l.ok ? '' : 'bad'
    $('log').textContent = l.ok ? `Log checked: ${l.lines} lines, none changed.` : `The log was changed at line ${l.broken_at}. Do not rely on this board.`
    $('fresh').textContent = `Updated ${new Date().toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' })}`
  } catch (x) { if (x.status === 401 || x.status === 403) return leave(x.message); $('fresh').textContent = `Not updated. ${x.message}` }
}
function leave(why = '') { sessionStorage.removeItem('key'); key = ''; cases = []; review = []; $('desk').hidden = $('out').hidden = true; $('door').hidden = false; $('who').textContent = ''; $('wrong').textContent = why }
async function enter() {
  try {
    const me = await ask('me')
    if (me.role !== 'inspector') return leave('This is not an inspector key.')
    sessionStorage.setItem('key', key); $('who').textContent = me.name; $('door').hidden = true; $('desk').hidden = $('out').hidden = false; await load()
  } catch (x) { leave(x.message) }
}
$('door').onsubmit = e => { e.preventDefault(); key = $('key').value.trim(); $('key').value = ''; void enter() }
$('out').onclick = () => leave()
$('find').oninput = draw
setInterval(() => { if (key && !document.hidden) void load() }, 30_000)
if (key) void enter()
