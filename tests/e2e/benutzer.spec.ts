import { ADMIN, abdeckungSichern, anmelden, expect, test } from '../hilfsmittel/fixtures';

test.describe('Benutzerverwaltung', () => {
  test.beforeEach(async ({ page }) => {
    await anmelden(page, ADMIN);
    await page.goto('/users.php');
  });

  test('FA-702, FA-703, FA-704: Benutzer anlegen, umbenennen und löschen @kern', async ({ page }) => {
    const name = `Neu ${Date.now()}-${process.pid}`;
    await page.getByRole('button', { name: 'Benutzer hinzufügen' }).click();
    await expect(page.locator('#modal-title')).toHaveText('Benutzer hinzufügen');
    await expect(page.locator('#login-url-container')).toBeHidden();
    await page.fill('#user-name', name);
    await page.check('#user-is_admin');
    await abdeckungSichern(page);
    await page.getByRole('button', { name: 'Speichern' }).click();

    const karte = page.locator('.card', { hasText: name });
    await expect(karte.locator('.badge')).toHaveText('Admin');
    await karte.click();
    await expect(page.locator('#user-is_admin')).toBeChecked();
    await page.fill('#user-name', `${name} B`);
    await page.uncheck('#user-is_admin');
    await abdeckungSichern(page);
    await page.getByRole('button', { name: 'Speichern' }).click();
    await expect(karte).toContainText(`${name} B`);
    await expect(karte.locator('.badge')).toHaveCount(0);

    await karte.click();
    page.once('dialog', (dialog) => dialog.dismiss());
    await page.getByRole('button', { name: 'Benutzer löschen' }).click();
    await expect(page.locator('#userModal')).toBeVisible();
    await abdeckungSichern(page);
    page.once('dialog', (dialog) => dialog.accept());
    await page.getByRole('button', { name: 'Benutzer löschen' }).click();
    await expect(karte).toHaveCount(0);
  });

  test('FA-704, FA-705: Eigener Eintrag zeigt Login-Link, aber kein Löschen', async ({ page }) => {
    await page.locator('.card', { hasText: 'Admin User' }).click();
    await expect(page.locator('#user-login-url')).toHaveValue('http://einkauf.test/login.php?hash=admin-user-hash-123456');
    await expect(page.getByRole('button', { name: 'Benutzer löschen' })).toBeHidden();
  });

  test('FA-901: Dialog schließt mit Zurück, Abbrechen und Klick daneben', async ({ page }) => {
    const dialog = page.locator('#userModal');
    const karte = page.locator('.card', { hasText: 'Admin User' });
    await karte.click();
    await expect(dialog).toBeVisible();
    await page.goBack();
    await expect(dialog).toBeHidden();
    await karte.click();
    await dialog.getByRole('button', { name: 'Abbrechen' }).click();
    await expect(dialog).toBeHidden();
    await karte.click();
    await dialog.click({ position: { x: 5, y: 5 } });
    await expect(dialog).toBeHidden();
    await expect(page).toHaveURL(/users\.php/);
  });
});
