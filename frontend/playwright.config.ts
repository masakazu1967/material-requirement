import { defineConfig, devices } from '@playwright/test';

// 画面の流れの試験。API はテスト用の代わり（e2e/fakeApi.ts）で置き換え、外部の接続は使わない。
export default defineConfig({
  testDir: './e2e',
  fullyParallel: true,
  reporter: [['list']],
  use: { baseURL: 'http://localhost:5173', trace: 'retain-on-failure' },
  webServer: {
    command: 'npx vite --port 5173 --strictPort',
    url: 'http://localhost:5173',
    reuseExistingServer: !process.env.CI,
    env: { VITE_AUTH_MODE: 'test' },
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
});
