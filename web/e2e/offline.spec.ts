// Opens the built app once, waits until every file is kept, cuts the network, then uses the app.
import AxeBuilder from '@axe-core/playwright'
import { expect, test, type BrowserContext, type Page } from '@playwright/test'

const SCREENS = ['home', 'scan', 'type', 'shop', 'recalls', 'radar', 'works', 'give', 'take']
let context: BrowserContext, page: Page
const faults: string[] = []

test.beforeAll(async ({ browser }) => {
  context = await browser.newContext({ viewport: { width: 375, height: 812 }, reducedMotion: 'reduce' }); page = await context.newPage()
  page.on('pageerror', e => faults.push(e.message))
  await page.goto('/')
  await page.evaluate(() => navigator.serviceWorker.ready)
  await page.waitForFunction(() => !!navigator.serviceWorker.controller)
  await context.setOffline(true)
})
test.afterAll(() => context.close())
const open = async (screen: string, lang = 'en') => {
  await page.evaluate(l => { localStorage.lang = l }, lang)
  await page.goto('about:blank'); await page.goto(`/#${screen}`)
  await expect(page.locator('main h1, main h2').first()).toBeVisible()
}

const faultsOf = async (name: string) => {
  const { violations } = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa']).analyze()
  return violations.map(v => `${name}: ${v.id} ${v.nodes[0].html.slice(0, 140)}`)
}

for (const lang of ['en', 'ta']) test(`every screen opens offline and fits a phone, ${lang}`, async () => {
  for (const s of SCREENS) {
    const t = Date.now(); await open(s, lang); const ms = Date.now() - t
    expect(ms, `${s} took ${ms} ms`).toBeLessThan(2000)
    expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth), `${s} is too wide`).toBeLessThanOrEqual(0)
  }
  expect(await page.evaluate(() => fetch('https://example.com').then(() => 'online', () => 'offline'))).toBe('offline')
})
for (const lang of ['en', 'ta']) test(`no accessibility fault on any screen, ${lang}`, async () => {
  for (const s of SCREENS) {
    await open(s, lang)
    expect(await faultsOf(s)).toEqual([])
  }
})
test('a pack photo is read and matched offline', async () => {
  await open('scan'); await page.locator('input[type=file]').setInputFiles('../demo/1_listed_coldrif.jpg')
  await expect(page).toHaveURL(/#result/, { timeout: 40_000 })
  await expect(page.locator('main')).toContainText('SR-13')
  expect(await faultsOf('result')).toEqual([])
})
test('typed details reach an answer with the keyboard only', async () => {
  await open('type'); await page.locator('main input').first().focus()
  await page.keyboard.type('SR-13'); await page.keyboard.press('Enter')
  await expect(page).toHaveURL(/#result/)
  await expect(page.locator('main')).not.toContainText(/\bsafe\b/i)
})
test('five fast taps on Set all aside open each case once', async () => {
  await open('shop')
  await page.locator('input[type=file]').setInputFiles('public/demo/shop.csv')
  const all = page.getByRole('button', { name: /^Set all \d+ aside$/ }); await expect(all).toBeVisible({ timeout: 30_000 })
  const n = Number((await all.innerText()).match(/\d+/)![0])
  await all.evaluate(b => { for (let i = 0; i < 5; i++) (b as HTMLButtonElement).click() })
  await page.waitForTimeout(800); await open('recalls')
  await expect(page.locator('.case')).toHaveCount(n)
  expect(await faultsOf('recalls with cases')).toEqual([])
  await open('shop'); expect(await faultsOf('shop with a file')).toEqual([])
})
test('a file that is not a stock file gets a message, not a crash', async () => {
  await open('shop'); const other = page.locator('input[type=file]')
  await other.setInputFiles({ name: 'x.xlsx', mimeType: 'application/octet-stream', buffer: Buffer.from('not a sheet') })
  await expect(page.getByRole('alert').first()).toBeVisible()
})
test('nothing threw an error during all of this', () => { expect(faults).toEqual([]) })
