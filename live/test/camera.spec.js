// The camera of the page. Chromium plays a picture again and again as if a camera saw it.
import { mkdtempSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { chromium, expect, test } from '@playwright/test'
import sharp from 'sharp'

/** [pack] stands in front of the camera. Without one, Chromium's own test pattern does, which is no medicine. */
async function camera(pack, size, work) {
  const args = ['--use-fake-ui-for-media-stream', '--use-fake-device-for-media-stream']
  if (pack) { const one = await sharp(fileURLToPath(new URL(`../../demo/${pack}.jpg`, import.meta.url))).resize(1280, 960, { fit: 'contain', background: '#555' }).jpeg({ quality: 92 }).toBuffer(), film = join(mkdtempSync(join(tmpdir(), 'pack-')), 'pack.mjpeg'); writeFileSync(film, Buffer.concat(Array(30).fill(one))); args.push(`--use-file-for-fake-video-capture=${film}`) }
  const browser = await chromium.launch({ args })
  try {
    const page = await (await browser.newContext({ viewport: size, permissions: ['camera'] })).newPage(), wrong = []; page.on('pageerror', (e) => wrong.push(e.message))
    await page.goto('http://localhost:4180/#scan'); await expect(page.getByText('Official lists up to')).toBeVisible({ timeout: 45_000 }); await page.context().setOffline(true)
    await work(page); expect(wrong).toEqual([])
  } finally { await browser.close() }
}
const press = (page, name) => page.getByRole('button', { name, exact: true }).click()
const streams = (page) => page.evaluate(() => [...document.querySelectorAll('video')].some((v) => v.srcObject?.active))
test.skip(({ browserName }) => browserName !== 'chromium', 'only Chromium can play a picture as a camera')
test.beforeEach(() => test.setTimeout(120_000))

test('a listed pack in front of the camera is a match, and the camera stops', async ({ viewport }, info) => camera('box/1_coldrif', viewport, async (page) => {
  await press(page, 'Use my camera'); const a = page.locator('[data-answer]'); await expect(a).toBeVisible({ timeout: 40_000 }); await expect(a).toHaveAttribute('data-answer', 'MATCH')
  await page.screenshot({ path: `pictures/camera_match.${info.project.name.replace(' ', '_')}.jpg`, type: 'jpeg', quality: 70, fullPage: true })
  await expect.poll(() => streams(page), { timeout: 20_000 }).toBe(false); await expect(a).toHaveAttribute('data-answer', 'MATCH')
  await press(page, 'Scan next'); await expect(page.getByRole('button', { name: 'Use my camera' })).toBeVisible()
}))

test('a near match asks for the missing fact and goes on watching', async ({ viewport }) => camera('6_one_character_away', viewport, async (page) => {
  await press(page, 'Use my camera'); const a = page.locator('[data-answer]'); await expect(a).toBeVisible({ timeout: 40_000 }); await expect(a).toHaveAttribute('data-answer', 'NEAR')
  const show = a.locator('button.dark'); if (await show.count()) { await show.click(); await expect(a).toHaveCount(0); await expect(a).toBeVisible({ timeout: 40_000 }) }
  await expect(a).toHaveAttribute('data-answer', 'NEAR')
}))

test('no medicine in view: no answer, one line, then three other ways', async ({ viewport }, info) => camera('', viewport, async (page) => {
  await press(page, 'Use my camera'); await expect(page.getByText('Show a medicine pack')).toBeVisible({ timeout: 15_000 })
  await page.waitForTimeout(11_000); await expect(page.locator('[data-answer]')).toHaveCount(0); await expect(page.locator('.pill span')).toHaveCount(0)
  await expect(page.locator('.others .white')).toHaveCount(3); await page.screenshot({ path: `pictures/camera_nothing.${info.project.name.replace(' ', '_')}.jpg`, type: 'jpeg', quality: 70, fullPage: true })
  await press(page, 'Back'); await expect.poll(() => streams(page)).toBe(false)
}))

test('a round with the camera counts one pack once', async ({ viewport }, info) => camera('box/4_fever', viewport, async (page) => {
  await press(page, 'Whole box'); await press(page, 'Use my camera'); await expect(page.locator('.count')).toHaveText('1 pack', { timeout: 40_000 }); await page.waitForTimeout(6_000); await expect(page.locator('.count')).toHaveText('1 pack')
  await page.screenshot({ path: `pictures/camera_round.${info.project.name.replace(' ', '_')}.jpg`, type: 'jpeg', quality: 70, fullPage: true })
  await press(page, 'Done'); await expect(page.locator('[data-batch="XFV51288"]')).toBeVisible()
}))
