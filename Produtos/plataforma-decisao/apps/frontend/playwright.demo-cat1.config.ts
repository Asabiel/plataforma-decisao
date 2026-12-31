import { defineConfig, devices } from '@playwright/test';

export default defineConfig({
  testDir: './e2e-suite',
  testMatch: /demo-categoria-1-nativo\.spec\.ts/,
  timeout: 180_000,
  expect: {
    timeout: 20_000,
  },
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list']],
  outputDir: process.env['PLAYWRIGHT_VIDEO_DIR'] || './test-results/demo-cat1',
  use: {
    baseURL: process.env['PORTAL_URL'] || 'http://localhost:4200',
    video: 'on',
    screenshot: 'off',
    trace: 'off',
    ...devices['Desktop Chrome'],
  },
});
