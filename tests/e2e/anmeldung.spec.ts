import { ADMIN, TESTNUTZER, anmelden, expect, test } from '../hilfsmittel/fixtures';

test.describe('Anmeldung', () => {
  test('FA-101: Login-Link führt zum Einkaufzettel @kern', async ({ page }) => {
    await anmelden(page);
    await expect(page.locator('.bottom-nav')).toBeVisible();
    await expect(page.getByRole('link', { name: 'Profil' })).toBeVisible();
    await expect(page.locator('.nav-item[href="users.php"]')).toHaveCount(0);
    await anmelden(page, ADMIN);
    await expect(page.locator('.nav-item[href="users.php"]')).toBeVisible();
  });

  test('FA-104: Anmeldung über localStorage, wenn Cookies fehlen @kern', async ({ page, context }) => {
    await anmelden(page);
    expect(await page.evaluate(() => localStorage.getItem('einkauf_hash'))).toBe(TESTNUTZER);
    await context.clearCookies();
    await page.goto('/login.php');
    await expect(page).toHaveURL(/start\.php/);
  });

  test('FA-105: Abmelden löscht auch den gespeicherten Zugang', async ({ page }) => {
    await anmelden(page);
    await page.goto('/logout.php');
    await expect(page).toHaveURL(/login\.php/);
    await expect(page.getByText('Bitte verwenden Sie Ihren persönlichen Login-Link.')).toBeVisible();
    expect(await page.evaluate(() => localStorage.getItem('einkauf_hash'))).toBeNull();
  });

  test('FA-102: Ungültiger Link zeigt eine Fehlermeldung', async ({ page }) => {
    await page.goto('/login.php?hash=falsch');
    await expect(page.locator('.error')).toHaveText('Ungültiger Login-Link.');
  });
});
