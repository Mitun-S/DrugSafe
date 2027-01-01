// A newcomer walks through the page. After loading, the network is off for good.
import { expect, test } from '@playwright/test'

async function open(page, at = '') {
  const wrong = []; page.on('pageerror', (e) => wrong.push(e.message)); page.on('console', (m) => m.type() === 'error' && wrong.push(m.text()))
  await page.goto('./' + at); await expect(page.getByText('Official lists up to')).toBeVisible({ timeout: 45_000 })
  await page.context().setOffline(true)
  const asked = []; page.on('request', (r) => r.url().startsWith('blob:') || asked.push(r.url()))
  return { wrong, asked }
}
const go = (page, id) => page.evaluate((h) => { location.hash = h }, id)
const answer = async (page) => { await page.getByRole('button', { name: 'Scan this pack' }).click(); const a = page.locator('[data-answer]'); await expect(a).toBeVisible({ timeout: 20_000 }); return a.getAttribute('data-answer') }

test('all eleven steps work with the network off', async ({ page }) => {
  const { wrong, asked } = await open(page)
  await page.getByRole('button', { name: 'Start the tour' }).click()
  await page.getByRole('button', { name: 'Mfg. Lic. No.' }).click(); await expect(page.getByText('licence of the factory')).toBeVisible()
  await page.getByRole('button', { name: 'B.No.: EX 2041' }).click(); await expect(page.getByText('Yes, this is the batch number')).toBeVisible()
  await expect(page.getByRole('button', { name: 'B.No.: EX 2041', pressed: true })).toHaveCSS('background-color', 'rgb(31, 63, 191)')
  for (const want of ['MATCH', 'NEAR', 'NOT_LISTED']) { await page.getByRole('button', { name: 'Next', exact: true }).click(); expect(await answer(page)).toBe(want) }
  await page.getByRole('button', { name: 'Next', exact: true }).click()
  await expect(page.getByText('It may contain poison')).toBeVisible(); await page.getByRole('button', { name: 'Show the doctor' }).click(); await expect(page.getByText('SR-13').last()).toBeVisible()
  await page.getByRole('button', { name: 'Next', exact: true }).click()
  await page.getByRole('button', { name: 'Check' }).click(); await expect(page.locator('[data-answer=MATCH]')).toBeVisible()
  await page.getByRole('button', { name: 'Next', exact: true }).click()
  await page.getByRole('button', { name: 'Use the sample stock file' }).click(); await expect(page.getByText('in 1,000 lines')).toBeVisible()
  await page.getByRole('button', { name: 'Next', exact: true }).click()
  await page.getByRole('button', { name: 'Set it aside' }).first().click(); await expect(page.getByText('of 5 still on the shelf')).toContainText('4')
  await page.getByRole('button', { name: 'Next', exact: true }).click(); await expect(page.getByText('DrugSafe.apk')).toBeVisible()
  await page.getByRole('button', { name: 'Next', exact: true }).click(); await expect(page.getByText('missed').first()).toBeVisible()
  expect(asked).toEqual([]); expect(wrong).toEqual([])
})

test('a batch code alone is never a match, and no word promises anything', async ({ page }) => {
  await open(page, '#search')
  await page.getByLabel('Expiry').fill(''); await page.getByLabel('Name of the medicine').fill('')
  await page.getByRole('button', { name: 'Check' }).click(); await expect(page.locator('[data-answer]')).not.toHaveAttribute('data-answer', 'MATCH')
  for (const h of ['start', 'not-listed', 'search', 'install', 'proof', 'scan']) { await go(page, h); await expect(page.locator('main')).not.toContainText(/\bsafe to (use|take)\b|\bgenuine\b|100 ?%/i) }
})

test('hostile text stays text', async ({ page }) => {
  await open(page, '#shop')
  const evil = '<img src=x onerror="window.hit=1">'
  await page.locator('input[type=file]').setInputFiles({ name: 's.csv', mimeType: 'text/csv', buffer: Buffer.from(`Batch,Name,Expiry\nSR-13,Coldrif ${evil.replaceAll('"', '""')},04/2027\n`) })
  await expect(page.getByText('in 1 lines')).toBeVisible(); await go(page, 'search'); await page.getByLabel('Batch', { exact: true }).fill(evil); await page.getByRole('button', { name: 'Check' }).click()
  await expect(page.locator('[data-answer]')).toBeVisible(); expect(await page.evaluate(() => window.hit)).toBeUndefined()
})

test('a broken photo ends with one sentence, and nothing is wider than the screen', async ({ page }) => {
  await open(page, '#scan')
  await page.locator('input[type=file]').setInputFiles({ name: 'x.jpg', mimeType: 'image/jpeg', buffer: Buffer.from('no picture') })
  await expect(page.getByText('This photo could not be opened')).toBeVisible()
  for (const h of ['start', 'batch', 'match', 'near', 'not-listed', 'taken', 'search', 'shop', 'aside', 'install', 'proof', 'scan']) { await go(page, h); await page.waitForTimeout(60); expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth), h).toBeLessThanOrEqual(0) }
})
