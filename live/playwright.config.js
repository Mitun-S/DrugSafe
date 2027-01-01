import { defineConfig, devices } from '@playwright/test'

const wide = { viewport: { width: 1280, height: 860 } }, small = { viewport: { width: 360, height: 740 } }
export default defineConfig({
  testDir: 'test', testMatch: '*.spec.js', timeout: 60_000, fullyParallel: true, reporter: 'list', forbidOnly: true,
  use: { baseURL: 'http://localhost:4180/' },
  webServer: { command: 'npx vite preview --port 4180 --strictPort', url: 'http://localhost:4180/', reuseExistingServer: !process.env.CI },
  projects: [['chromium', 'Desktop Chrome'], ['firefox', 'Desktop Firefox'], ['webkit', 'Desktop Safari']].flatMap(([name, d]) => [{ name, use: { ...devices[d], ...wide } }, { name: `${name} small`, use: { ...devices[d], ...small } }]),
})
