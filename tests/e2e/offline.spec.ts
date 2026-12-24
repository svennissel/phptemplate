import { ADMIN, anmelden, artikel, artikelHinzufuegen, expect, neueListe, syncAbwarten, test } from '../hilfsmittel/fixtures';

test.describe('Offline und Synchronisation', () => {
  test.beforeEach(async ({ page }) => { await anmelden(page); });

  test('FA-501, FA-502: Änderungen ohne Netz werden vorgemerkt und nachgesendet @kern', async ({ page, context }) => {
    await neueListe(page);
    await artikelHinzufuegen(page, 'Brot');
    await context.setOffline(true);
    await page.fill('#item-input', 'Milch');
    await page.keyboard.press('Enter');
    await artikel(page, 'Brot').getByRole('button', { name: 'Menge erhöhen' }).click();
    await expect(artikel(page, 'Milch')).toHaveClass(/is-temporary/);
    await expect(page.locator('#sync-indicator')).toBeVisible();

    await context.setOffline(false);
    await page.evaluate(() => window.dispatchEvent(new Event('online')));
    await expect(artikel(page, 'Milch')).not.toHaveClass(/is-temporary/);
    await expect(page.locator('#sync-indicator')).toBeHidden();
    // Der nachgesendete Eintrag ist sofort voll bedienbar.
    await artikel(page, 'Milch').getByRole('button', { name: 'Menge erhöhen' }).click();
    await syncAbwarten(page);
    await page.reload();
    await expect(artikel(page, 'Milch').locator('.amount-value')).toHaveText('2');
    await expect(artikel(page, 'Brot').locator('.amount-value')).toHaveText('2');
  });

  test('FA-501: Serverfehler verliert keine Änderung', async ({ page }) => {
    const liste = await neueListe(page);
    await page.route('**/api/sync.php', (route) => route.fulfill({ status: 500, body: '{}' }));
    await page.fill('#item-input', 'Käse');
    await page.keyboard.press('Enter');
    await expect(artikel(page, 'Käse')).toHaveClass(/is-temporary/);
    await page.unroute('**/api/sync.php');
    // Beim nächsten Laden wird die Warteschlange gesendet, danach steht der Eintrag auf dem Server.
    await page.goto(`/start.php?id=${liste}`);
    await syncAbwarten(page);
    await page.reload();
    await expect(artikel(page, 'Käse')).toHaveCount(1);
  });

  test('FA-501: Offline angelegter und gelöschter Eintrag bleibt gelöscht', async ({ page, context }) => {
    const liste = await neueListe(page);
    await context.setOffline(true);
    await page.fill('#item-input', 'Irrtum');
    await page.keyboard.press('Enter');
    await artikel(page, 'Irrtum').getByRole('button', { name: 'Löschen' }).click();
    await expect(artikel(page, 'Irrtum')).toHaveCount(0, { timeout: 5000 });
    await context.setOffline(false);
    await page.evaluate(() => window.dispatchEvent(new Event('online')));
    await syncAbwarten(page);
    await page.goto(`/start.php?id=${liste}`);
    await expect(artikel(page, 'Irrtum')).toHaveCount(0, { timeout: 1000 });
  });

  test('NFA-04: Verlorene Antwort führt nicht zu doppelten Einträgen', async ({ page }) => {
    const liste = await neueListe(page);
    // Der Server verarbeitet die Anfrage, die Antwort geht unterwegs verloren.
    await page.route('**/api/sync.php', async (route) => { await route.fetch(); await route.abort(); }, { times: 1 });
    await page.fill('#item-input', 'Milch');
    await page.keyboard.press('Enter');
    await expect(artikel(page, 'Milch')).toHaveClass(/is-temporary/);
    await page.waitForTimeout(500);
    await page.evaluate(() => window.dispatchEvent(new Event('online')));
    await syncAbwarten(page);
    await page.goto(`/start.php?id=${liste}`);
    await expect(artikel(page, 'Milch')).toHaveCount(1, { timeout: 1000 });
  });

  test('FA-303: Löschen gilt auch nach einem Seitenwechsel innerhalb der Frist', async ({ page }) => {
    const liste = await neueListe(page);
    await artikelHinzufuegen(page, 'Butter');
    await artikel(page, 'Butter').getByRole('button', { name: 'Löschen' }).click();
    await page.goto('/profil.php');
    await syncAbwarten(page);
    await page.goto(`/start.php?id=${liste}`);
    await expect(artikel(page, 'Butter')).toHaveCount(0);
  });

  test('FA-307: Gleichzeitig eingetragener Artikel wird zusammengeführt', async ({ page, browser }) => {
    const liste = await neueListe(page);
    const andere = await (await browser.newContext()).newPage();
    await anmelden(andere, ADMIN);
    await andere.goto(`/start.php?id=${liste}`);
    await artikelHinzufuegen(andere, 'Milch');
    await artikelHinzufuegen(page, 'milch');
    await page.reload();
    await expect(page.locator('.shopping-item')).toHaveCount(1);
    await expect(artikel(page, 'Milch')).toBeVisible();
    await andere.context().close();
  });
});
