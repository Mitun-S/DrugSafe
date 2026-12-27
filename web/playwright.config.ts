import { defineConfig } from '@playwright/test'
// Uses the Chrome already on the computer, so no browser is downloaded. Run `npm run build` first.
export default defineConfig({
  testDir: 'e2e', workers: 1, timeout: 60_000, reporter: 'list', outputDir: 'node_modules/.e2e',
  use: { baseURL: 'http://localhost:4173', channel: process.env.E2E_BROWSER ?? 'chrome', trace: 'retain-on-failure' },
  webServer: { command: 'npm run preview', url: 'http://localhost:4173', reuseExistingServer: true },
})
