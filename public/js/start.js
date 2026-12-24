/**
 * Einkaufzettel: Einträge, Vorschläge und Dialog für neue Listen (start.html.twig).
 */
const UNDO_MILLISECONDS = 3000;

/** Vergleichsschlüssel für Artikelnamen, passend zu itemKey() in includes/shopping.php. */
function itemKey(name) {
    return name.trim().replace(/\s+/g, ' ').toLowerCase();
}

/** Verweis auf den Eintrag für den Server: bis zur Bestätigung per UUID, danach per ID. */
function itemReference(itemEl) {
    return itemEl.dataset.itemUuid
        ? { item_uuid: itemEl.dataset.itemUuid }
        : { item_id: parseInt(itemEl.dataset.itemId) };
}

/** Hebt einen Eintrag hervor, der schon auf der Liste steht. */
function highlightItem(itemEl) {
    if (itemEl.classList.contains('to-delete')) undoItemDeletion(itemEl);
    itemEl.scrollIntoView({ block: 'center', behavior: 'smooth' });
    itemEl.classList.remove('highlight');
    void itemEl.offsetWidth; // Animation neu starten
    itemEl.classList.add('highlight');
}

function createItemElement(id, uuid, name, amount) {
    const li = document.createElement('li');
    li.className = 'card shopping-item';
    li.dataset.itemId = id;
    li.dataset.itemUuid = uuid;
    li.classList.add('is-temporary');

    li.innerHTML = `
        <div class="card-link shopping-item-row">
            <div class="card-main shopping-item-main">
                <div class="card-title"></div>
            </div>
            <div class="amount-control">
                <button type="button" class="amount-btn" onclick="updateAmount(this.closest('.shopping-item'), 1)" aria-label="Menge erhöhen">
                    <i class="fa-solid fa-plus"></i>
                </button>
                <span class="amount-value">${amount}</span>
                <button type="button" class="amount-btn" onclick="updateAmount(this.closest('.shopping-item'), -1)" aria-label="Menge verringern">
                    <i class="fa-solid fa-minus"></i>
                </button>
            </div>
            <button type="button" class="shopping-item-delete" onclick="markItemForDeletion(this.closest('.shopping-item'))" aria-label="Löschen">
                <i class="fa-solid fa-trash-can"></i>
            </button>
            <button type="button" class="shopping-item-undo" onclick="undoItemDeletion(this.closest('.shopping-item'))" aria-label="Rückgängig" style="display:none;">
                <i class="fa-solid fa-rotate-left"></i>
            </button>
        </div>
    `;
    li.querySelector('.card-title').textContent = name;
    return li;
}

// Formular-Submit für Hinzufügen abfangen
const addItemForm = document.querySelector('.add-item-form');
const itemInput = document.getElementById('item-input');
const suggestionsDatalist = document.getElementById('suggestions');

if (itemInput) {
    let timeout = null;
    itemInput.addEventListener('input', function(e) {
        const q = this.value.trim();
        const listId = parseInt(addItemForm.elements.list_id.value);

        // Auswahl aus der Datalist erkennen: Browser lösen dabei ein input-Event
        // ohne inputType (Chrome) bzw. mit 'insertReplacementText' aus.
        // Beim normalen Tippen ist inputType z.B. 'insertText' – dann nicht sofort hinzufügen.
        const isSuggestionSelection = !e.inputType || e.inputType === 'insertReplacementText';
        if (isSuggestionSelection && q.length > 0) {
            const selected = Array.from(suggestionsDatalist.options).some(o => o.value === q);
            if (selected) {
                clearTimeout(timeout);
                suggestionsDatalist.innerHTML = '';
                addItemForm.requestSubmit();
                return;
            }
        }

        clearTimeout(timeout);

        if (q.length < 1 || listId === 0) {
            suggestionsDatalist.innerHTML = '';
            return;
        }

        timeout = setTimeout(async () => {
            try {
                const response = await fetch(`api/suggestions.php?list_id=${listId}&q=${encodeURIComponent(q)}`);
                const suggestions = await response.json();

                suggestionsDatalist.innerHTML = '';
                suggestions.forEach(s => {
                    const option = document.createElement('option');
                    option.value = s;
                    suggestionsDatalist.appendChild(option);
                });
            } catch (e) {
                console.error('Fehler beim Laden der Vorschläge', e);
            }
        }, 300);
    });
}

if (addItemForm) {
    addItemForm.addEventListener('submit', function(e) {
        e.preventDefault();
        const formData = new FormData(this);
        const name = formData.get('name').trim();
        const listId = parseInt(formData.get('list_id'));

        if (name && listId) {
            const existing = Array.from(document.querySelectorAll('.shopping-item'))
                .find(el => itemKey(el.querySelector('.card-title').textContent) === itemKey(name));
            if (existing) {
                suggestionsDatalist.innerHTML = '';
                this.reset();
                highlightItem(existing);
                return;
            }

            const uuid = createUuid();
            const tempId = 'temp-' + uuid;

            // Vorschläge leeren
            suggestionsDatalist.innerHTML = '';

            // Sofort in die Liste einfügen
            let listUl = document.querySelector('.shopping-items');
            if (!listUl) {
                // Falls die Liste vorher leer war, UL erstellen
                const noItemsMsg = document.querySelector('.no-items-msg');
                if (noItemsMsg) noItemsMsg.remove();

                listUl = document.createElement('ul');
                listUl.className = 'card-list shopping-items';
                document.querySelector('.add-item-form').after(listUl);
            }

            const newItemEl = createItemElement(tempId, uuid, name, 1);
            listUl.appendChild(newItemEl);

            addToSyncQueue('add_item', { list_id: listId, name: name, temp_id: tempId, item_uuid: uuid });

            this.reset();
            this.querySelector('input[name="name"]').focus();
        }
    });
}

// Nach dem Sync vorläufige Einträge auf die Server-ID umstellen, ohne die Seite neu zu laden.
window.addEventListener('sync-completed', function(e) {
    e.detail.results.forEach(res => {
        const itemEl = document.querySelector(`[data-item-id="${res.temp_id}"]`);
        if (!itemEl || !res.server_id) return;
        const existing = document.querySelector(`[data-item-id="${res.server_id}"]`);
        if (existing) {
            // Jemand anderes hatte denselben Artikel schon eingetragen.
            itemEl.remove();
            highlightItem(existing);
            return;
        }
        itemEl.dataset.itemId = res.server_id;
        delete itemEl.dataset.itemUuid;
        itemEl.classList.remove('is-temporary');
    });
    // Löschungen, die vor einem Seitenwechsel begonnen wurden, auch hier entfernen
    e.detail.queue.filter(change => change.action === 'delete_item').forEach(change => {
        document.querySelector(`[data-item-id="${change.data.item_id}"]`)?.remove();
    });
});

/**
 * Der Löschauftrag wird sofort gespeichert, aber erst nach der Rückgängig-Frist gesendet.
 * So geht er auch bei einem Seitenwechsel nicht verloren.
 */
function markItemForDeletion(itemEl) {
    if (!itemEl || itemEl.classList.contains('to-delete')) return;
    itemEl.classList.add('to-delete');
    itemEl.querySelector('.shopping-item-delete').style.display = 'none';
    itemEl.querySelector('.shopping-item-undo').style.display = 'inline-flex';

    itemEl.pendingDeletion = {
        queued: addToSyncQueue('delete_item', itemReference(itemEl), UNDO_MILLISECONDS),
        timer: setTimeout(() => itemEl.remove(), UNDO_MILLISECONDS)
    };
}

function undoItemDeletion(itemEl) {
    if (!itemEl || !itemEl.pendingDeletion) return;
    clearTimeout(itemEl.pendingDeletion.timer);
    itemEl.pendingDeletion.queued.then(removeFromSyncQueue);
    delete itemEl.pendingDeletion;
    itemEl.classList.remove('to-delete');
    itemEl.querySelector('.shopping-item-delete').style.display = 'inline-flex';
    itemEl.querySelector('.shopping-item-undo').style.display = 'none';
}

function updateAmount(itemEl, delta) {
    const amountValueEl = itemEl.querySelector('.amount-value');
    const currentAmount = parseInt(amountValueEl.textContent);
    const newAmount = Math.max(1, currentAmount + delta);
    if (newAmount !== currentAmount) {
        amountValueEl.textContent = newAmount;
        addToSyncQueue('update_item_amount', { ...itemReference(itemEl), delta: delta });
    }
}

function openCreateListDialog() {
    document.getElementById('list-name').value = '';
    document.getElementById('listModal').style.display = 'flex';
    history.pushState({listModalOpen: true}, '');
    setTimeout(function () { document.getElementById('list-name').focus(); }, 0);
}

function closeListModal(fromHistory = false) {
    document.getElementById('listModal').style.display = 'none';
    if (!fromHistory && history.state && history.state.listModalOpen) {
        history.back();
    }
}

window.addEventListener('click', function (event) {
    const modal = document.getElementById('listModal');
    if (event.target === modal) {
        closeListModal();
    }
});

window.addEventListener('popstate', function () {
    if (document.getElementById('listModal').style.display === 'flex') {
        closeListModal(true);
    }
});

// Hinweis nach dem Formular-Ersatzweg (start.php?vorhanden=…)
const highlighted = document.querySelector('.shopping-item.highlight');
if (highlighted) highlightItem(highlighted);
