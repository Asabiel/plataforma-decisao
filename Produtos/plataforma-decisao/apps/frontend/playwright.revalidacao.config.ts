import { defineConfig, devices } from '@playwright/test';

export default defineConfig({
  testDir: './e2e-suite',
  testMatch: /revalidacao-completa-plataforma\.spec\.ts/,
  timeout: 180_000,
  expect: {
    timeout: 15_000,
  },
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list']],
  use: {
    baseURL: process.env['PORTAL_URL'] || 'http://localhost:4200',
    trace: 'off',
    screenshot: 'off',
    video: 'off',
    ...devices['Desktop Chrome'],
  },
});
