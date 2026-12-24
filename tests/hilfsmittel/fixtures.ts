import { test as basis, expect, type Page } from '@playwright/test';
import { jsAbdeckung } from './js-abdeckung';

export { expect };
export type { Page };

export const TESTNUTZER = 'test-user-hash-123456';
export const ADMIN = 'admin-user-hash-123456';

const messungen = new WeakMap<Page, Promise<void>>();

/**
 * Sichert die JavaScript-Abdeckung der aktuellen Seite. Der Browser verwirft sie beim Seitenwechsel, deshalb
 * geschieht das vor goto() und reload() automatisch. Vor Klicks, die ein Formular absenden, selbst aufrufen.
 */
export async function abdeckungSichern(page: Page, weiter = true): Promise<void> {
  if (!messungen.has(page) || page.isClosed()) return;
  await messungen.get(page);
  const daten = await page.coverage.stopJSCoverage();
  if (daten.length > 0) await jsAbdeckung().add(daten);
  if (weiter) messungen.set(page, page.coverage.startJSCoverage());
  await messungen.get(page);
}

/** Wie `test` von Playwright, zeichnet aber im Projekt „handy“ die JavaScript-Abdeckung auf. */
export const test = basis.extend({
  page: async ({ page }, use, testInfo) => {
    if (testInfo.project.name === 'handy') {
      messungen.set(page, page.coverage.startJSCoverage());
      const goto = page.goto.bind(page);
      const reload = page.reload.bind(page);
      page.goto = async (...argumente) => { await abdeckungSichern(page); return goto(...argumente); };
      page.reload = async (...argumente) => { await abdeckungSichern(page); return reload(...argumente); };
    }
    await use(page);
    await abdeckungSichern(page, false);
  },
});

export async function anmelden(page: Page, hash = TESTNUTZER): Promise<void> {
  await page.goto(`/login.php?hash=${hash}`);
  await expect(page).toHaveURL(/start\.php/);
}

let zaehler = 0;
/** Legt eine eigene Liste an, damit Tests gleichzeitig laufen können. Liefert die Listen-ID. */
export async function neueListe(page: Page, praefix = 'Liste'): Promise<number> {
  const name = `${praefix} ${Date.now()}-${process.pid}-${zaehler++}`;
  await page.goto('/start.php');
  await page.getByRole('button', { name: 'Neuen Einkaufzettel erstellen' }).click();
  await page.fill('#list-name', name);
  await abdeckungSichern(page);
  await page.getByRole('button', { name: 'Erstellen', exact: true }).click();
  await expect(page.locator('.topbar-title')).toHaveText(name);
  return Number(new URL(page.url()).searchParams.get('id'));
}

export const artikel = (page: Page, name: string) => page.locator('.shopping-item', { hasText: name });

/** Fügt einen Artikel hinzu und wartet, bis der Server ihn bestätigt hat. */
export async function artikelHinzufuegen(page: Page, name: string): Promise<void> {
  await page.fill('#item-input', name);
  await page.keyboard.press('Enter');
  await expect(artikel(page, name)).toBeVisible();
  await expect(artikel(page, name)).not.toHaveClass(/is-temporary/);
}

/** Wartet, bis alle vorgemerkten Änderungen gesendet und aus der Warteschlange entfernt sind. */
export async function syncAbwarten(page: Page): Promise<void> {
  await expect.poll(() => page.evaluate(() => new Promise<number>((fertig, fehler) => {
    const oeffnen = indexedDB.open('einkauf_db');
    oeffnen.onerror = () => fehler(oeffnen.error);
    oeffnen.onsuccess = () => {
      const db = oeffnen.result;
      const anzahl = db.transaction('sync_queue').objectStore('sync_queue').count();
      anzahl.onsuccess = () => { db.close(); fertig(anzahl.result); };
    };
  }))).toBe(0);
}
