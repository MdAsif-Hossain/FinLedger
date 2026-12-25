import { defineConfig, devices } from '@playwright/test';
export default defineConfig({
  testDir: '../tests/browser',
  timeout: 30000,
  retries: 0,
  workers: 1,
  reporter: 'list',
  use: { baseURL: process.env.TEST_BASE_URL ?? 'http://127.0.0.1:18080', screenshot: 'off', video: 'off', trace: 'off' },
  projects: [
    { name: 'desktop', use: { ...devices['Desktop Chrome'], viewport: { width: 1440, height: 900 } } },
    { name: 'phone', use: { ...devices['Desktop Chrome'], viewport: { width: 390, height: 844 } } },
  ],
});
