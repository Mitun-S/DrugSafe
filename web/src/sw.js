// Keeps every file on the phone, so the app opens and works with no network.
const NAME = '__NAME__', FILES = __FILES__
self.addEventListener('install', e => e.waitUntil((async () => {
  const c = await caches.open(NAME)
  for (const f of FILES) if (!(await c.match(f, { ignoreVary: true }))) await c.add(new Request(f, { cache: 'reload' }))
  await self.skipWaiting()
})()))
self.addEventListener('activate', e => e.waitUntil((async () => {
  for (const k of await caches.keys()) if (k.startsWith('drugsafe-') && k !== NAME) await caches.delete(k)
  await self.clients.claim()
})()))
// These two headers let the reader use more than one processor core.
const shield = r => { const h = new Headers(r.headers); h.set('Cross-Origin-Opener-Policy', 'same-origin'); h.set('Cross-Origin-Embedder-Policy', 'require-corp'); return new Response(r.body, { status: r.status, statusText: r.statusText, headers: h }) }
self.addEventListener('fetch', e => {
  const u = new URL(e.request.url)
  if (e.request.method !== 'GET' || u.origin !== location.origin || /\/(api|board)(\/|$)/.test(u.pathname)) return // the recall server answers these itself
  e.respondWith((async () => {
    const c = await caches.open(NAME)
    if (u.pathname.includes('/ledger/')) { // lists: newest first, the kept copy when offline
      try { const r = await fetch(e.request); if (r.ok) { await c.put(e.request, r.clone()); return shield(r) } } catch { /* offline */ }
    }
    const hit = await c.match(e.request, { ignoreSearch: true, ignoreVary: true }) ?? (e.request.mode === 'navigate' ? await c.match('./', { ignoreVary: true }) : undefined)
    return shield(hit ?? await fetch(e.request))
  })())
})
