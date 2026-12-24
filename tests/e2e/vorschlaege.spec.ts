import { type Page, anmelden, artikel, artikelHinzufuegen, expect, neueListe, test } from '../hilfsmittel/fixtures';

/** Legt eine Liste an, auf der „Milch“ früher stand, und tippt „Mi“. */
async function milchVorschlagen(page: Page) {
  const liste = await neueListe(page);
  await artikelHinzufuegen(page, 'Milch');
  const id = Number(await artikel(page, 'Milch').getAttribute('data-item-id'));
  await page.request.post('/api/sync.php', { data: [{ action: 'delete_item', data: { item_id: id } }] });
  await page.goto(`/start.php?id=${liste}`);
  await expect(page.locator('.shopping-item')).toHaveCount(0);
  await page.locator('#item-input').pressSequentially('Mi');
  await expect(page.locator('#suggestions option')).toHaveCount(1);
  return page.locator('#item-input');
}

test.describe('Vorschläge', () => {
  test.beforeEach(async ({ page }) => { await anmelden(page); });

  for (const inputType of ['insertReplacementText', undefined]) {
    test(`FA-402: Ausgewählter Vorschlag wird sofort hinzugefügt (inputType ${inputType}) @kern`, async ({ page }) => {
      const eingabe = await milchVorschlagen(page);
      // Browser melden die Auswahl aus einer <datalist> ohne inputType oder mit insertReplacementText.
      await eingabe.evaluate((feld: HTMLInputElement, typ) => {
        feld.value = 'Milch';
        feld.dispatchEvent(new InputEvent('input', { bubbles: true, ...(typ ? { inputType: typ } : {}) }));
      }, inputType);
      await expect(artikel(page, 'Milch')).toHaveCount(1);
      await expect(eingabe).toHaveValue('');
      await expect(page.locator('#suggestions option')).toHaveCount(0);
    });
  }

  test('FA-403: Getippter Text wird erst mit Enter hinzugefügt', async ({ page }) => {
    const eingabe = await milchVorschlagen(page);
    await eingabe.pressSequentially('lch', { delay: 100 });
    await page.waitForTimeout(600);
    await expect(page.locator('.shopping-item')).toHaveCount(0);
    await expect(eingabe).toHaveValue('Milch');
    await page.keyboard.press('Enter');
    await expect(artikel(page, 'Milch')).toHaveCount(1);
  });

  test('FA-401: Leeres Feld entfernt Vorschläge, Netzfehler stört nicht', async ({ page }) => {
    const eingabe = await milchVorschlagen(page);
    await eingabe.fill('');
    await expect(page.locator('#suggestions option')).toHaveCount(0);
    await page.route('**/api/suggestions.php*', (route) => route.abort());
    await eingabe.pressSequentially('Mi');
    await page.waitForTimeout(500);
    await expect(eingabe).toHaveValue('Mi');
    await expect(page.locator('#suggestions option')).toHaveCount(0);
  });
});
