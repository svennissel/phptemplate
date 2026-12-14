import { test, expect } from '@playwright/test';

test.describe('Shopping List Suggestions Selection', () => {
    const testUserHash = 'test-user-hash-123456';

    async function prepareSuggestion(page, listName: string) {
        // Login
        await page.goto(`/login.php?hash=${testUserHash}`);
        await page.goto('/start.php');

        // Create a list
        await page.click('button[aria-label="Neuen Einkaufzettel erstellen"]');
        await page.fill('#list-name', listName);
        await page.click('button:has-text("Erstellen")');

        // Add an item (Milch)
        const input = page.locator('#item-input');
        await input.fill('Milch');
        await page.keyboard.press('Enter');
        
        // Wait for sync
        await expect(page.locator('.shopping-item .card-title')).toHaveText('Milch');

        // Delete the item to make it a suggestion
        await page.click('button[aria-label="Löschen"]');
        // Wait for undo timer (3s) + buffer
        await page.waitForTimeout(4000);
        await expect(page.locator('.shopping-item')).toHaveCount(0);

        // Type "Mi" and wait for suggestions
        await input.fill('Mi');
        
        // Wait for datalist to be populated
        await page.waitForFunction(() => {
            const datalist = document.getElementById('suggestions');
            return datalist && datalist.options.length > 0;
        });

        return input;
    }

    test('should add item immediately when selecting from suggestions', async ({ page }) => {
        const input = await prepareSuggestion(page, 'Test Selection');

        // Simulate datalist selection: browsers fire an input event with
        // inputType 'insertReplacementText' (Chrome: no inputType at all)
        await input.evaluate((el: HTMLInputElement) => {
            el.value = 'Milch';
            el.dispatchEvent(new InputEvent('input', { bubbles: true, inputType: 'insertReplacementText' }));
        });

        await expect(page.locator('.shopping-item .card-title')).toHaveText('Milch');
        await page.waitForTimeout(1000);
        await expect(page.locator('.shopping-item')).toHaveCount(1);
        await expect(input).toHaveValue('');
    });

    test('should NOT add item immediately when typed text equals a suggestion', async ({ page }) => {
        const input = await prepareSuggestion(page, 'Test Typing');

        // Type the rest of the word manually
        await input.press('End');
        await input.pressSequentially('lch', { delay: 400 });
        await page.waitForTimeout(1000);

        await expect(page.locator('.shopping-item')).toHaveCount(0);
        await expect(input).toHaveValue('Milch');

        // Enter adds it
        await page.keyboard.press('Enter');
        await expect(page.locator('.shopping-item .card-title')).toHaveText('Milch');
        await expect(page.locator('.shopping-item')).toHaveCount(1);
        await expect(input).toHaveValue('');
    });
});
