import { anmelden, artikel, artikelHinzufuegen, expect, neueListe, syncAbwarten, test } from '../hilfsmittel/fixtures';

test.describe('Einkaufzettel', () => {
  test.beforeEach(async ({ page }) => { await anmelden(page); });

  test('FA-201, FA-202: Liste anlegen und über die Navigation wechseln', async ({ page }) => {
    const erste = await neueListe(page);
    await artikelHinzufuegen(page, 'Nur in erster');
    await neueListe(page);
    await expect(page.getByText('Der Einkaufzettel ist leer.')).toBeVisible();
    // Ereignis statt Mausklick: Bei sehr vielen Listen ragt die Navigation aus dem Bild (BF-09).
    await page.locator(`.nav-item[href="start.php?id=${erste}"]`).dispatchEvent('click');
    await expect(artikel(page, 'Nur in erster')).toBeVisible();
    await expect(page.locator('.nav-item.active')).toHaveAttribute('href', `start.php?id=${erste}`);
  });

  test('FA-901: Dialog für neue Liste schließt mit Zurück, Abbrechen und Klick daneben', async ({ page }) => {
    await neueListe(page);
    const url = page.url();
    const dialog = page.locator('#listModal');
    const oeffnen = page.getByRole('button', { name: 'Neuen Einkaufzettel erstellen' });

    await oeffnen.click();
    await expect(page.locator('#list-name')).toBeFocused();
    await page.goBack();
    await expect(dialog).toBeHidden();

    await oeffnen.click();
    await dialog.getByRole('button', { name: 'Abbrechen' }).click();
    await expect(dialog).toBeHidden();

    await oeffnen.click();
    await dialog.click({ position: { x: 5, y: 5 } });
    await expect(dialog).toBeHidden();
    await expect(page).toHaveURL(url);
  });

  test('FA-301, FA-302: Eintrag hinzufügen und Menge ändern @kern', async ({ page }) => {
    await neueListe(page);
    await artikelHinzufuegen(page, 'Bananen');
    await expect(page.locator('#item-input')).toHaveValue('');
    await expect(page.locator('#item-input')).toBeFocused();

    const zeile = artikel(page, 'Bananen');
    const menge = zeile.locator('.amount-value');
    await expect(menge).toHaveText('1');
    await zeile.getByRole('button', { name: 'Menge erhöhen' }).click();
    await zeile.getByRole('button', { name: 'Menge erhöhen' }).click();
    await expect(menge).toHaveText('3');
    await zeile.getByRole('button', { name: 'Menge verringern' }).click();
    await expect(menge).toHaveText('2');

    await syncAbwarten(page);
    await page.reload();
    await expect(menge).toHaveText('2');
    await zeile.getByRole('button', { name: 'Menge verringern' }).click();
    await zeile.getByRole('button', { name: 'Menge verringern' }).click();
    await expect(menge).toHaveText('1');
  });

  test('FA-303: Löschen lässt sich 3 Sekunden lang rückgängig machen @kern', async ({ page }) => {
    await neueListe(page);
    await artikelHinzufuegen(page, 'Butter');
    const zeile = artikel(page, 'Butter');

    await zeile.getByRole('button', { name: 'Löschen' }).click();
    await expect(zeile).toHaveClass(/to-delete/);
    await zeile.getByRole('button', { name: 'Rückgängig' }).click();
    await expect(zeile).not.toHaveClass(/to-delete/);
    await page.waitForTimeout(3300);
    await expect(zeile).toBeVisible();

    await zeile.getByRole('button', { name: 'Löschen' }).click();
    await expect(zeile).toHaveCount(0, { timeout: 5000 });
    await syncAbwarten(page);
    await page.reload();
    await expect(page.getByText('Der Einkaufzettel ist leer.')).toBeVisible();
  });

  test('FA-305: Lange Wörter werden umbrochen', async ({ page }) => {
    await neueListe(page);
    await artikelHinzufuegen(page, 'Donaudampfschifffahrtselektrizitätenhauptbetriebswerkbauunterbeamtengesellschaft');
    const breite = await page.evaluate(() => [document.documentElement.scrollWidth, window.innerWidth]);
    expect(breite[0]).toBeLessThanOrEqual(breite[1]);
  });

  // Bekannte Fehler: Die Tests beschreiben das gewünschte Verhalten und dürfen erst nach der Behebung bestehen.
  test('NFA-01: Name wird direkt nach dem Hinzufügen als Text angezeigt', async ({ page }) => {
    await neueListe(page);
    await page.fill('#item-input', '<b>Fett</b>');
    await page.keyboard.press('Enter');
    await expect(page.locator('.shopping-item .card-title')).toHaveText('<b>Fett</b>', { timeout: 2000 });
  });

  test('FA-307: Vorhandener Artikel wird hervorgehoben statt doppelt angelegt @kern', async ({ page }) => {
    await neueListe(page);
    await artikelHinzufuegen(page, 'Bio Milch');
    await artikel(page, 'Bio Milch').getByRole('button', { name: 'Löschen' }).click();
    await page.fill('#item-input', ' bio  MILCH');
    await page.keyboard.press('Enter');
    await expect(page.locator('.shopping-item')).toHaveCount(1);
    await expect(page.locator('.shopping-item')).toHaveClass(/highlight/);
    // Das begonnene Löschen ist damit zurückgenommen.
    await expect(page.locator('.shopping-item')).not.toHaveClass(/to-delete/);
    await expect(page.locator('#item-input')).toHaveValue('');
  });

  test('FA-202: Auch bei vielen Listen sind alle Ziele erreichbar', async ({ page }) => {
    const erste = await neueListe(page, 'Sehr langer Listenname');
    for (let i = 0; i < 8; i++) await neueListe(page);
    await page.goto(`/start.php?id=${erste}`);
    await expect(page.locator('.nav-item.active')).toBeInViewport({ ratio: 0.9 });
    await page.locator('.bottom-nav a[href="profil.php"]').click();
    await expect(page).toHaveURL(/profil\.php/);
    expect(await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)).toBeLessThanOrEqual(0);
  });
});
