// A newcomer walks through the page. After loading, the network is off for good.
import { expect, test } from '@playwright/test'
import { guide, own, steps, text } from '../page/text.js'

async function open(page, at = '') {
  const wrong = []; page.on('pageerror', (e) => wrong.push(e.message)); page.on('console', (m) => m.type() === 'error' && wrong.push(m.text()))
  await page.goto('./' + at); await expect(page.getByText('Official lists up to')).toBeVisible({ timeout: 45_000 })
  await page.context().setOffline(true)
  const asked = []; page.on('request', (r) => r.url().startsWith('blob:') || asked.push(r.url()))
  return { wrong, asked }
}
const go = (page, id) => page.evaluate((h) => { location.hash = h }, id)
const press = (page, name) => page.getByRole('button', { name, exact: true }).click()
const next = (page) => press(page, 'Next')
const pack = (page, batch) => page.locator(`[data-batch="${batch}"]`)
const answer = async (page) => { await press(page, 'Scan this pack'); const a = page.locator('[data-answer]'); await expect(a).toBeVisible({ timeout: 45_000 }); return a.getAttribute('data-answer') }
const wider = (page) => page.evaluate(() => document.documentElement.scrollWidth - innerWidth)
const all = ['start', 'round', 'new-list', 'bill', 'paper', 'match', 'near', 'taken', 'shop', 'aside', 'proof', 'batch', 'search', 'install', 'scan', 'app', 'app/scan', 'app/type', 'app/recalls', 'app/paper', 'app/card', 'app/mine', 'app/round', 'app/bill', 'app/throw', 'app/stock']

test('all steps work with the network off', async ({ page }) => {
  test.setTimeout(300_000)
  const { wrong, asked } = await open(page)
  await press(page, 'Step by step')
  // the whole box, with the lists of October
  await press(page, 'Show these 7 packs'); await expect(pack(page, 'SR-13')).toBeVisible({ timeout: 150_000 })
  await expect(page.locator('article')).toHaveCount(7); await expect(page.locator('.box')).not.toContainText(/null|undefined|NaN/); await expect(pack(page, 'XFV51288')).toContainText('Coldrif')
  for (const [b, todo] of Object.entries({ 'SR-13': 'NO', XCW60219: 'ASK', XFV51288: 'ASK', XWR26441: 'ASK', XAS70335: 'ASK', GTDI6068: 'NOTHING', XPN40127: 'NOTHING' })) await expect(pack(page, b), b).toHaveAttribute('data-todo', todo)
  await expect(pack(page, 'XCW60219')).toContainText('S.O. 3385(E)'); await expect(pack(page, 'XFV51288')).toContainText('Paracetamol is also in'); await expect(pack(page, 'XWR26441')).toContainText('Ask before taking it together')
  await press(page, 'Card for the pharmacist'); await expect(page.locator('.note')).toContainText('GTDI6068'); await expect(page.locator('.note')).toContainText('https://')
  // the list of November comes, and one pack changes
  await next(page); await press(page, 'Take the list of November 2026'); await expect(pack(page, 'GTDI6068')).toHaveAttribute('data-todo', 'NO'); await expect(page.getByText('1 of your packs is on the new list')).toBeVisible()
  await expect(pack(page, 'XPN40127')).toHaveAttribute('data-todo', 'NOTHING')
  // the bill
  await next(page); await press(page, 'Read this bill'); await expect(page.getByText('XTM40917')).toBeVisible({ timeout: 90_000 }); for (const b of ['XDL90101', 'XMF33871', 'XPN40127']) await expect(page.getByText(b)).toBeVisible()
  await page.getByRole('button', { name: /^Add \d packs$/ }).click(); await expect(pack(page, 'XTM40917')).toBeVisible(); await expect(page.locator('article')).toHaveCount(10)
  await go(page, 'bill')
  // a prescription: nothing is chosen by itself, a name comes from its first letters, and the card asks
  await next(page); await press(page, 'Show the lines'); await expect(page.getByText('Choose each line with a medicine')).toBeVisible({ timeout: 90_000 }); await expect(page.getByText('In your box')).toHaveCount(0)
  await page.getByRole('button', { name: 'Write what you read' }).first().click(); await page.getByLabel('Medicine and strength').fill('ibu 400 mg'); await page.getByRole('button', { name: 'Ibuprofen' }).or(page.getByRole('button', { name: 'ibuprofen' })).first().click(); await expect(page.getByLabel('Medicine and strength')).toHaveValue('Ibuprofen 400 mg')
  await page.getByLabel('When, as written').fill('1-0-1'); await press(page, 'Save'); await expect(page.getByText('Usually: morning, night')).toBeVisible(); await expect(page.locator('.paper')).not.toContainText(/null|undefined|NaN/)
  await page.getByRole('button', { name: 'I cannot read it' }).first().click(); await expect(page.getByText('You cannot read this line')).toBeVisible()
  await press(page, 'Card for the pharmacist'); await expect(page.locator('.note')).toContainText('Does 1-0-1 mean morning, night?'); await expect(page.locator('.note')).toContainText('Which medicine is it?')
  for (const want of ['MATCH', 'NEAR']) { await next(page); expect(await answer(page)).toBe(want) }
  await expect(page.getByText('It looks like a failed batch. Not certain yet.')).toBeVisible()
  await next(page)
  await expect(page.getByText('It may contain poison')).toBeVisible(); await press(page, 'Show the doctor'); await expect(page.getByText('SR-13').last()).toBeVisible()
  await next(page); await press(page, 'Use the sample stock file'); await expect(page.getByText('in 1,000 lines')).toBeVisible()
  await next(page); await page.getByRole('button', { name: 'Set it aside' }).first().click(); await expect(page.getByText('4 of 5 still on the shelf')).toBeVisible()
  await next(page); await expect(page.getByText('missed').first()).toBeVisible()
  await next(page); await page.getByRole('button', { name: 'Mfg. Lic. No.' }).click(); await expect(page.getByText('licence of the factory')).toBeVisible()
  await page.getByRole('button', { name: 'B.No.: EX 2041' }).click(); await expect(page.getByText('Yes, this is the batch number')).toBeVisible()
  await expect(page.getByRole('button', { name: 'B.No.: EX 2041', pressed: true })).toHaveCSS('background-color', 'rgb(31, 63, 191)')
  await next(page); await press(page, 'Check'); await expect(page.locator('[data-answer=MATCH]')).toBeVisible()
  await next(page); await expect(page.getByText('DrugSafe.apk')).toBeVisible()
  expect(asked).toEqual([]); expect(wrong).toEqual([])
})

test('the guide leads into the app, and every feature of its menu works with the network off', async ({ page }) => {
  test.setTimeout(300_000)
  const { wrong, asked } = await open(page)
  for (const want of ['Scan one pack', 'Check a prescription', 'If somebody already took it']) await expect(page.getByRole('heading', { name: want })).toBeVisible()
  await page.locator('.move').getByRole('link', { name: 'Dive in' }).click()
  const menu = async (name) => { await page.locator('.places').getByRole('link', { name: 'Menu' }).click(); await page.locator('.groups').getByRole('link', { name }).click() }
  for (const want of ['Check a medicine', 'From the doctor', 'Medicines at home', 'Help now', 'Lists and shops']) await expect(page.getByRole('heading', { name: want })).toBeVisible()
  for (const number of ['112', '108', '1800116117']) await expect(page.locator(`a[href="tel:${number}"]`)).toBeVisible()
  await menu(/^My medicines/); await expect(page.getByText('Show your medicines one after another')).toBeVisible()
  await menu(/^Scan a pack/); expect(await answer(page)).toBe('MATCH'); await press(page, 'I already took it'); await expect(page.getByText('It may contain poison')).toBeVisible()
  await menu(/^Type batch/); await expect(page.getByLabel('Batch', { exact: true })).toHaveValue(''); await page.getByLabel('Batch', { exact: true }).fill('XQZ70001'); await page.getByLabel('Expiry').fill('05/2031'); await page.getByLabel('Name of the medicine').fill('Made pack'); await press(page, 'Check'); await expect(page.locator('[data-answer=NOT_LISTED]')).toBeVisible(); await press(page, 'Keep in My medicines'); await expect(pack(page, 'XQZ70001')).toBeVisible()
  await menu(/^Recalls/); await page.getByRole('searchbox').fill('SR-13'); await expect(page.locator('main li').filter({ hasText: 'Coldrif' }).first()).toBeVisible()
  await menu(/^Check a prescription/); await press(page, 'Show the lines'); await expect(page.getByText('Choose each line with a medicine')).toBeVisible({ timeout: 90_000 })
  await menu(/^Photo of a bill/); await press(page, 'Read this bill'); await expect(page.getByText('XTM40917')).toBeVisible({ timeout: 90_000 }); await page.getByRole('button', { name: /^Add \d packs$/ }).click(); await expect(pack(page, 'XTM40917')).toBeVisible()
  await menu(/^Show my medicines/); await press(page, 'Show these 7 packs'); await expect(pack(page, 'SR-13')).toHaveAttribute('data-todo', 'NO', { timeout: 150_000 })
  await menu(/^Card for the pharmacist/); await expect(page.locator('.note')).toContainText('SR-13')
  await menu(/^How to throw it away/); await expect(page.getByText('take-back place')).toBeVisible()
  await menu(/^Check a stock file/); await press(page, 'Use the sample stock file'); await expect(page.getByText('in 1,000 lines')).toBeVisible()
  await expect(page.locator('main')).not.toContainText(/null|undefined|NaN/); expect(asked).toEqual([]); expect(wrong).toEqual([])
})

test('a pack is kept, corrected, thrown away and asked about', async ({ page }) => {
  const { wrong } = await open(page, '#search')
  const type = async (batch, exp, name) => { await go(page, 'search'); await page.getByLabel('Batch', { exact: true }).fill(batch); await page.getByLabel('Expiry').fill(exp); await page.getByLabel('Name of the medicine').fill(name); await press(page, 'Check') }
  await type('XQZ70001', '01/2024', 'Made pack'); await expect(page.locator('[data-answer=NOT_LISTED]')).toBeVisible(); await press(page, 'Keep in My medicines')
  // expired: how to throw it away
  const old = pack(page, 'XQZ70001'); await expect(old).toHaveAttribute('data-todo', 'NO'); await old.getByRole('button', { name: 'How to throw it away' }).click(); await expect(page.locator('.note')).toContainText('take-back place'); await page.locator('.note').getByRole('button', { name: 'Back' }).click()
  // a wrong date is refused, a right one and the ingredient are taken
  await old.getByRole('button', { name: 'Edit' }).click(); await page.getByLabel('Expiry').fill('13/20'); await press(page, 'Save'); await expect(page.getByRole('alert')).toContainText('04/2027')
  await page.getByLabel('Expiry').fill('04/2031'); await page.getByLabel('What is in it').fill('Paracetamol 500 mg'); await expect(page.getByRole('alert')).toHaveCount(0); await page.getByLabel('What is in it').press('Enter'); await expect(old).toContainText('Paracetamol 500 mg'); await expect(old).toContainText('April 2031'); await expect(old).toHaveAttribute('data-todo', 'NO') // an edit never takes a warning away
  // the batch of a failed one: the box says it, and leads to what to do after taking it
  await old.getByRole('button', { name: 'Edit' }).click(); await page.getByLabel('Batch', { exact: true }).fill('SR-13'); await page.getByLabel('Name of the medicine').fill('Coldrif'); await page.getByLabel('Expiry').fill('04/2027'); await press(page, 'Save')
  await expect(pack(page, 'SR-13')).toHaveAttribute('data-todo', 'NO'); await pack(page, 'SR-13').getByRole('button', { name: 'I already took it' }).click(); await expect(page.getByText('It may contain poison')).toBeVisible()
  await go(page, 'round'); await pack(page, 'SR-13').getByRole('button', { name: 'Edit' }).click(); await press(page, 'Remove'); await expect(page.locator('article')).toHaveCount(0)
  expect(wrong).toEqual([])
})

test('two medicines with one batch number are two packs, and a line without a batch is said to be unchecked', async ({ page }) => {
  const { wrong } = await open(page, '#search')
  for (const name of ['Telmisartan 40 mg', 'Metformin 500 mg']) { await go(page, 'search'); await page.getByLabel('Batch', { exact: true }).fill('XQZ70002'); await page.getByLabel('Expiry').fill('05/2031'); await page.getByLabel('Name of the medicine').fill(name); await press(page, 'Check'); await press(page, 'Keep in My medicines'); await expect(page.locator('article').filter({ hasText: name })).toHaveCount(1) }
  await expect(pack(page, 'XQZ70002')).toHaveCount(2); await pack(page, 'XQZ70002').filter({ hasText: 'Metformin' }).getByRole('button', { name: 'Edit' }).click(); await press(page, 'Remove'); await expect(pack(page, 'XQZ70002')).toHaveCount(1); await expect(pack(page, 'XQZ70002')).toContainText('Telmisartan')
  await go(page, 'shop'); await page.locator('input[type=file]').setInputFiles({ name: 'stock.csv', mimeType: 'text/csv', buffer: Buffer.from('Batch,Item,Expiry\n,Telmisartan,05/2031\nSR-13,Coldrif,04/2027\n') })
  await expect(page.getByText('1 listed and 0 to look at again, in 2 lines')).toBeVisible(); await expect(page.locator('.unread')).toHaveText('1: No batch number'); expect(wrong).toEqual([])
})

test('reads aloud only with a voice of this device, and says what the screen says', async ({ page }) => {
  await page.addInitScript(() => {
    const on = Object.assign(new EventTarget(), { all: [{ lang: 'en-US', localService: false }], said: [], getVoices() { return this.all }, cancel() {}, speak(u) { this.said.push([u.lang, u.text]) } })
    Object.defineProperty(window, 'speechSynthesis', { value: on, configurable: true }); window.SpeechSynthesisUtterance = function (t) { this.text = t }
  })
  await open(page, '#search'); await press(page, 'Check'); await expect(page.locator('[data-answer=MATCH]')).toBeVisible(); await expect(page.getByRole('button', { name: 'Read aloud' })).toHaveCount(0)
  await page.evaluate(() => { speechSynthesis.all = [{ lang: 'en-US', localService: true }, { lang: 'en-IN', localService: true }]; speechSynthesis.dispatchEvent(new Event('voiceschanged')) })
  await press(page, 'Read aloud'); const [lang, said] = (await page.evaluate(() => speechSynthesis.said))[0]
  expect(lang).toBe('en-IN'); expect(said).toContain('Match. Do not use this medicine'); expect(said).toContain('S R - 1 3')
})

test('a batch code alone is never a match, and no word promises anything', async ({ page }) => {
  await open(page, '#search')
  await page.getByLabel('Expiry').fill(''); await page.getByLabel('Name of the medicine').fill('')
  await press(page, 'Check'); await expect(page.locator('[data-answer]')).not.toHaveAttribute('data-answer', 'MATCH')
  for (const h of all) { await go(page, h); await expect(page.locator('main')).not.toContainText(/\bsafe to (use|take)\b|\bgenuine\b|100 ?%/i) }
})

test('the sentences of the page are short, the same in all languages, and promise nothing', () => {
  const places = (s) => [...s.matchAll(/%\d/g)].map((m) => m[0]).sort().join(), long = [], odd = []
  const look = (k, trio) => { expect(trio.length, k).toBe(3); expect(new Set(trio.map(places)).size, k).toBe(1); for (const s of trio) { for (const one of s.split(/[.?!।:]\s/)) if (one.trim().split(/\s+/).length > 16) long.push(`${k}: ${one}`); if (/[\u2013\u2014]|\bsafe\b|\bgenuine\b|பாதுகாப்பான|सुरक्षित/i.test(s)) odd.push(`${k}: ${s}`) } }
  for (const [k, trio] of Object.entries(text)) look(k, trio)
  for (const k of Object.keys(steps)) for (const f of ['name', 'title', 'todo', 'see']) { const trio = ['en', 'ta', 'hi'].map((t) => guide(t, k)[f]); if (trio[0]) look(`${k}.${f}`, trio); else expect(trio.every((x) => !x), `${k}.${f}`).toBe(true) }
  expect(long).toEqual([]); expect(odd).toEqual([])
})

test('hostile text stays text', async ({ page }) => {
  await open(page, '#shop')
  const evil = '<img src=x onerror="window.hit=1">'
  await page.locator('input[type=file]').setInputFiles({ name: 's.csv', mimeType: 'text/csv', buffer: Buffer.from(`Batch,Name,Expiry\nSR-13,Coldrif ${evil.replaceAll('"', '""')},04/2027\n`) })
  await expect(page.getByText('in 1 lines')).toBeVisible(); await go(page, 'search'); await page.getByLabel('Batch', { exact: true }).fill('ZQ1'); await page.getByLabel('Name of the medicine').fill(evil); await press(page, 'Check'); await expect(page.locator('[data-answer]')).toBeVisible()
  await press(page, 'Keep in My medicines'); await pack(page, 'ZQ1').getByRole('button', { name: 'Edit' }).click(); await page.getByLabel('What is in it').fill(evil); await press(page, 'Save'); await expect(pack(page, 'ZQ1')).toBeVisible()
  expect(await page.evaluate(() => window.hit)).toBeUndefined()
})

test('a broken photo ends with one sentence, and nothing is wider than the screen', async ({ page }) => {
  await open(page, '#scan')
  await page.locator('input[type=file]').setInputFiles({ name: 'x.jpg', mimeType: 'image/jpeg', buffer: Buffer.from('no picture') })
  await expect(page.getByText('This photo could not be opened')).toBeVisible()
  for (const h of all) { await go(page, h); await page.waitForTimeout(60); expect(await wider(page), h).toBeLessThanOrEqual(0) }
})

// Every step in every language, normal and with letters of twice the size. The pictures are looked at by a person.
for (const tongue of (process.env.PICTURES ?? '').split(' ').filter(Boolean)) for (const big of [false, true]) test(`pictures ${tongue} ${big ? 200 : 100}`, async ({ page }, info) => {
  test.setTimeout(400_000)
  const { wrong } = await open(page), faults = [], o = (k, ...p) => own(tongue, k, ...p), tag = `${tongue}.${info.project.name.includes('small') ? 'small' : 'wide'}${big ? '_big' : ''}`
  await page.locator('header select').selectOption(tongue); if (big) await page.evaluate(() => { document.documentElement.style.fontSize = '200%' })
  const see = async (n) => {
    await page.waitForTimeout(250); if ((await wider(page)) > 0) faults.push(`${n}: wider than the screen`)
    faults.push(...(await page.evaluate(() => [...document.querySelectorAll('button, a.button, label.button, h1, h2, h3, dt, legend')].filter((e) => e.offsetParent && e.scrollWidth > e.clientWidth + 2 && getComputedStyle(e).display !== 'inline').map((e) => `cut off: ${e.textContent.trim().slice(0, 60)}`))).map((f) => `${n}: ${f}`))
    faults.push(...(await page.evaluate((big) => [...document.querySelectorAll('button, h1, h2, h3, .pill b, .one, .count, .say, .lead, article p')].filter((e) => e.offsetParent).flatMap((e) => {
      const out = big && parseFloat(getComputedStyle(e).fontSize) < 24 ? [`too small: ${e.textContent.trim().slice(0, 40)}`] : [], walk = document.createTreeWalker(e, NodeFilter.SHOW_TEXT)
      while (walk.nextNode()) for (const w of walk.currentNode.data.matchAll(/[^\s\-/]+/g)) { const r = document.createRange(); r.setStart(walk.currentNode, w.index); r.setEnd(walk.currentNode, w.index + w[0].length); if (new Set([...r.getClientRects()].map((x) => Math.round(x.top / 12))).size > 1) out.push(`a word in two lines: ${w[0]}`) }
      return out
    }), big)).map((f) => `${n}: ${f}`))
    if (/\b(null|undefined|NaN)\b/.test(await page.locator('main').innerText())) faults.push(`${n}: an empty value`)
    await page.screenshot({ path: `pictures/${n}.${tag}.jpg`, type: 'jpeg', quality: 60, fullPage: true })
  }
  const scan = async (k) => { await go(page, k); await page.getByRole('button', { name: o('scan_this'), exact: true }).click(); await expect(page.locator('[data-answer]')).toBeVisible({ timeout: 60_000 }); await see(`${k}_answer`) }
  await see('start'); await go(page, 'round'); await see('round'); await page.getByRole('button', { name: o('show_packs', 7), exact: true }).click(); await page.waitForTimeout(6000); await see('round_runs')
  await expect(page.locator('article')).toHaveCount(7, { timeout: 200_000 }); await see('round_list')
  await go(page, 'new-list'); await page.locator('.lists button').click(); await see('new_list')
  await go(page, 'bill'); await page.getByRole('button', { name: o('read_bill'), exact: true }).click(); await expect(page.getByText('XTM40917')).toBeVisible({ timeout: 90_000 }); await see('bill_lines')
  await go(page, 'paper'); await see('paper'); await page.getByRole('button', { name: o('read_paper'), exact: true }).click(); await expect(page.locator('.paper article').first()).toBeVisible({ timeout: 90_000 }); await see('paper_lines')
  await page.locator('.paper article button').first().click(); await page.locator('.paper input').first().fill('Ibuprofen 400 mg'); await page.locator('.paper input').last().fill('1-0-1 pc'); await see('paper_edit'); await page.locator('.paper form .go').click(); await expect(page.locator('.paper h3')).toBeVisible(); await see('paper_told'); await page.locator('.paper p > .go').click(); await see('paper_card')
  await go(page, 'match'); await page.getByRole('button', { name: o('scan_this'), exact: true }).click(); await page.waitForTimeout(500); await see('match_runs'); await expect(page.locator('[data-answer]')).toBeVisible({ timeout: 60_000 }); await see('match_answer'); await scan('near')
  await go(page, 'taken'); await expect(page.locator('.care')).toBeVisible({ timeout: 20_000 }); await see('taken'); await go(page, 'shop'); await page.getByRole('button', { name: o('sample_stock'), exact: true }).click(); await expect(page.locator('.sum')).toBeVisible(); await see('shop')
  for (const k of ['aside', 'proof', 'batch', 'search', 'install', 'scan', 'app', 'app/scan', 'app/type', 'app/recalls', 'app/mine', 'app/stock']) { await go(page, k); await see(k.replace('/', '_')) }
  expect(faults).toEqual([]); expect(wrong).toEqual([])
})
