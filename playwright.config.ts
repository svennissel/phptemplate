import { defineConfig, devices } from '@playwright/test';

// Aufruf nur über ./dev test e2e. Die Adresse existiert ausschließlich im Docker-Netz der Testumgebung.
export default defineConfig({
  testDir: './tests/e2e',
  outputDir: './build/test-results',
  globalSetup: './tests/hilfsmittel/js-abdeckung-start.ts',
  globalTeardown: './tests/hilfsmittel/js-abdeckung-ende.ts',
  fullyParallel: true,
  forbidOnly: !!process.env.CI,
  retries: process.env.CI ? 1 : 0,
  workers: process.env.CI ? 2 : 4,
  reporter: [['list'], ['html', { open: 'never', outputFolder: './build/playwright-report' }]],
  timeout: 15000,
  use: {
    baseURL: 'http://einkauf.test/',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    locale: 'de-DE',
    timezoneId: 'Europe/Berlin',
  },
  projects: [
    // Hauptziel: Smartphone. Alle Tests laufen hier, nur hier wird JavaScript-Abdeckung gemessen.
    { name: 'handy', use: { ...devices['Pixel 5'] } },
    // Kerntests zusätzlich in anderen Browsern (iPhone, Firefox)
    { name: 'iphone', use: { ...devices['iPhone 12'] }, grep: /@kern/ },
    { name: 'firefox', use: { ...devices['Desktop Firefox'] }, grep: /@kern/ },
  ],
});
