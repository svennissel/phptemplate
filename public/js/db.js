/**
 * Offline-Datenbank-Management für die Einkaufsliste.
 * Verwendet IndexedDB zur lokalen Speicherung und Synchronisation.
 */

const DB_NAME = 'einkauf_db';
const DB_VERSION = 1;
const STORE_ITEMS = 'items'; // ungenutzt, bleibt wegen bestehender Datenbanken
const STORE_SYNC = 'sync_queue';

let db;

/**
 * Initialisiert die IndexedDB.
 */
async function initDB() {
    return new Promise((resolve, reject) => {
        const request = indexedDB.open(DB_NAME, DB_VERSION);

        request.onupgradeneeded = (event) => {
            const db = event.target.result;
            if (!db.objectStoreNames.contains(STORE_ITEMS)) {
                db.createObjectStore(STORE_ITEMS, { keyPath: 'id' });
            }
            if (!db.objectStoreNames.contains(STORE_SYNC)) {
                db.createObjectStore(STORE_SYNC, { keyPath: 'id', autoIncrement: true });
            }
        };

        request.onsuccess = (event) => {
            db = event.target.result;
            resolve(db);
        };

        request.onerror = (event) => {
            console.error('IndexedDB Fehler:', event.target.error);
            reject(event.target.error);
        };
    });
}

/**
 * Zufällige ID. crypto.randomUUID() gibt es nur unter HTTPS, daher der Ersatz für die lokale Entwicklung.
 */
function createUuid() {
    if (crypto.randomUUID) return crypto.randomUUID();
    const bytes = crypto.getRandomValues(new Uint8Array(16));
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    const hex = Array.from(bytes, b => b.toString(16).padStart(2, '0')).join('');
    return hex.replace(/^(.{8})(.{4})(.{4})(.{4})(.{12})$/, '$1-$2-$3-$4-$5');
}

/** Macht eine Anfrage an die IndexedDB als Promise verfügbar. */
function dbRequest(request) {
    return new Promise((resolve, reject) => {
        request.onsuccess = () => resolve(request.result);
        request.onerror = () => reject(request.error);
    });
}

async function syncStore(mode) {
    if (!db) await initDB();
    return db.transaction([STORE_SYNC], mode).objectStore(STORE_SYNC);
}

/**
 * Fügt eine Änderung zur Sync-Queue hinzu. Die op_id sorgt dafür, dass der Server sie nur einmal anwendet.
 *
 * @param {number} delay Millisekunden, die die Änderung noch zurückgenommen werden kann
 * @returns {Promise<number>} ID in der Queue, für removeFromSyncQueue()
 */
async function addToSyncQueue(action, data, delay = 0) {
    const store = await syncStore('readwrite');
    const id = await dbRequest(store.add({
        op_id: createUuid(),
        action,
        data,
        timestamp: Date.now(),
        not_before: Date.now() + delay
    }));
    updateSyncIcon(true);
    triggerSync();
    return id;
}

/** Nimmt eine noch nicht gesendete Änderung zurück. */
async function removeFromSyncQueue(id) {
    const store = await syncStore('readwrite');
    await dbRequest(store.delete(id));
    triggerSync();
}

/**
 * Zeigt oder versteckt das Sync-Icon.
 */
function updateSyncIcon(show) {
    const icon = document.getElementById('sync-indicator');
    if (icon) {
        icon.style.display = show ? 'flex' : 'none';
    }
}

let isSyncing = false;
let syncTimer = null;

/**
 * Sendet alle fälligen Änderungen. Läuft nie doppelt; was währenddessen dazukommt, folgt im nächsten Durchgang.
 */
async function triggerSync() {
    if (isSyncing) return;
    isSyncing = true;
    try {
        while (await sendDueChanges()) { /* weiter, bis nichts Fälliges mehr da ist */ }
    } catch (error) {
        console.error('Sync fehlgeschlagen:', error);
    } finally {
        isSyncing = false;
    }
}

/** @returns {Promise<boolean>} true, wenn etwas gesendet wurde */
async function sendDueChanges() {
    const queue = await dbRequest((await syncStore('readonly')).getAll());
    updateSyncIcon(queue.length > 0);

    const now = Date.now();
    const due = queue.filter(change => (change.not_before || 0) <= now);
    clearTimeout(syncTimer);
    if (queue.length > due.length) {
        const next = Math.min(...queue.filter(change => !due.includes(change)).map(change => change.not_before));
        syncTimer = setTimeout(triggerSync, Math.max(50, next - now));
    }
    if (due.length === 0) return false;

    const response = await fetch('api/sync.php', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(due)
    });
    if (!response.ok) return false;
    const { results = [] } = await response.json();

    // Nur Gesendetes entfernen, inzwischen kann Neues dazugekommen sein.
    const store = await syncStore('readwrite');
    await Promise.all(due.map(change => dbRequest(store.delete(change.id))));
    window.dispatchEvent(new CustomEvent('sync-completed', { detail: { queue: due, results } }));
    return true;
}

// Beim Start, regelmäßig und sobald das Netz zurück ist
triggerSync();
setInterval(triggerSync, 30000);
window.addEventListener('online', triggerSync);
