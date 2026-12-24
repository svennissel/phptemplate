import { type Page, ADMIN, abdeckungSichern, anmelden, artikelHinzufuegen, expect, neueListe, test } from '../hilfsmittel/fixtures';

const BILD = 'public/web-app-manifest-192x192.png';

/** Eigener Benutzer pro Test, damit Profilbilder andere Tests nicht beeinflussen. */
async function alsNeuerBenutzer(page: Page): Promise<string> {
  const name = `Profil ${Date.now()}-${process.pid}`;
  await anmelden(page, ADMIN);
  await page.request.post('/users.php', { form: { id: '', name, action: 'save' } });
  await page.goto('/users.php');
  await page.getByText(name).click();
  await page.goto(await page.locator('#user-login-url').inputValue());
  await expect(page).toHaveURL(/start\.php/);
  return name;
}

test.describe('Profil', () => {
  test('FA-601: Profil zeigt Namen und kopierbaren Login-Link', async ({ page }) => {
    await anmelden(page);
    await page.goto('/profil.php');
    await expect(page.locator('.profile-name')).toHaveText('Test User');
    await expect(page.locator('#profile-login-url')).toHaveValue(/\/login\.php\?hash=test-user-hash-123456$/);
    await page.locator('#copy-icon-btn').click();
    await expect(page.locator('#copy-icon-btn')).toHaveClass(/copied/);
    await expect(page.locator('#copy-icon-btn')).not.toHaveClass(/copied/, { timeout: 4000 });
  });

  test('FA-601: Kopieren nutzt die Zwischenablage oder den Ersatzweg', async ({ page }) => {
    await page.addInitScript(() => {
      const fenster = window as unknown as { kopiert: string; scheitern: boolean };
      Object.defineProperty(window, 'isSecureContext', { value: true });
      Object.defineProperty(navigator, 'clipboard', {
        value: {
          writeText: async (text: string) => {
            if (fenster.scheitern) throw new Error('verweigert');
            fenster.kopiert = text;
          },
        },
      });
    });
    await anmelden(page);
    await page.goto('/profil.php');
    await page.locator('#profile-login-url').click();
    await expect(page.locator('#copy-icon-btn')).toHaveClass(/copied/);
    expect(await page.evaluate(() => (window as unknown as { kopiert: string }).kopiert)).toContain('login.php?hash=');

    await page.reload();
    await page.evaluate(() => { (window as unknown as { scheitern: boolean }).scheitern = true; });
    await page.locator('#profile-login-url').click();
    await expect(page.locator('#copy-icon-btn')).toHaveClass(/copied/);
  });

  test('FA-602, FA-306, FA-901: Bild zuschneiden, speichern und groß ansehen', async ({ page }) => {
    const name = await alsNeuerBenutzer(page);
    await page.goto('/profil.php');
    const dialog = page.locator('#cropModal');

    await page.setInputFiles('#profile_image_input', BILD);
    await expect(dialog).toBeVisible();
    await dialog.getByRole('button', { name: 'Abbrechen' }).click();
    await expect(dialog).toBeHidden();

    await page.setInputFiles('#profile_image_input', []);
    await page.setInputFiles('#profile_image_input', BILD);
    await expect(dialog).toBeVisible();
    await page.goBack();
    await expect(dialog).toBeHidden();

    await page.setInputFiles('#profile_image_input', []);
    await page.setInputFiles('#profile_image_input', BILD);
    await expect(page.locator('.cr-image')).toHaveAttribute('width', '192');
    await page.waitForTimeout(300);
    await abdeckungSichern(page);
    await dialog.getByRole('button', { name: 'Speichern' }).click();
    await expect(page.locator('.avatar img')).toHaveAttribute('src', /uploads\/logos\/[0-9a-f]+\.webp/);

    await neueListe(page);
    await artikelHinzufuegen(page, 'Milch');
    await page.reload();
    const vorschau = page.locator(`.user-icon-list img[title="${name}"]`);
    const gross = page.locator('#imageModal');
    await vorschau.click();
    await expect(gross).toBeVisible();
    await page.goBack();
    await expect(gross).toBeHidden();
    await vorschau.click();
    await gross.click();
    await expect(gross).toBeHidden();
  });
});
