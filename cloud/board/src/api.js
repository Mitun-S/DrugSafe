/** Every call to the server. The key stays in this tab and is gone when the tab is closed. */
export const keyring = {
  get: () => sessionStorage.getItem('key') ?? '',
  set: (k) => (k ? sessionStorage.setItem('key', k) : sessionStorage.removeItem('key')),
}

export class Refused extends Error {
  constructor(status, title, detail) {
    super(detail ? `${title}. ${detail}` : title)
    this.status = status
  }
}

export async function call(path, body, type = 'application/json') {
  let r
  try {
    r = await fetch('/api' + path, {
      method: body === undefined ? 'GET' : 'POST',
      headers: { 'X-Key': keyring.get(), ...(body === undefined ? {} : { 'content-type': type }) },
      body: body === undefined ? undefined : type === 'application/json' ? JSON.stringify(body) : body,
      signal: AbortSignal.timeout(10_000),
    })
  } catch {
    throw new Refused(0, 'The server does not answer', 'Try again.')
  }
  const answer = await r.json().catch(() => ({}))
  if (!r.ok) throw new Refused(r.status, answer.title ?? 'The server refused', answer.detail)
  return answer
}

/** Calls [heard] when something changed and [state] when the line opens or drops. Read with fetch, because EventSource cannot send a key. */
export function listen(heard, state) {
  const stop = new AbortController()
  ;(async () => {
    while (!stop.signal.aborted) {
      try {
        const r = await fetch('/api/events', { headers: { 'X-Key': keyring.get() }, signal: stop.signal })
        if (!r.ok) throw new Error()
        state(true)
        heard()
        const reader = r.body.pipeThrough(new TextDecoderStream()).getReader()
        for (let part; !(part = await reader.read()).done; ) if (part.value.includes('data: changed')) heard()
      } catch {}
      state(false)
      await new Promise((ok) => setTimeout(ok, 1000))
    }
  })()
  return () => stop.abort()
}

export const month = (ym) => (ym ? new Date(ym + '-01T00:00:00Z').toLocaleDateString('en-IN', { month: 'short', year: 'numeric', timeZone: 'UTC' }) : 'not known')

/** Which letters of a code are not in the other one, by the longest part they share. */
export function marked(a, b) {
  const A = [...a], B = [...b.toUpperCase()], n = A.length, m = B.length
  const t = Array.from({ length: n + 1 }, () => new Array(m + 1).fill(0))
  for (let i = n - 1; i >= 0; i--) for (let j = m - 1; j >= 0; j--) t[i][j] = A[i].toUpperCase() === B[j] ? t[i + 1][j + 1] + 1 : Math.max(t[i + 1][j], t[i][j + 1])
  const out = []
  for (let i = 0, j = 0; i < n; i++) {
    while (j < m && A[i].toUpperCase() !== B[j] && t[i][j + 1] >= t[i + 1][j]) j++
    const same = j < m && A[i].toUpperCase() === B[j]
    out.push({ letter: A[i], other: !same })
    if (same) j++
  }
  return out
}
