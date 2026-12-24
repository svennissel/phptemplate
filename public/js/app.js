/**
 * Auf jeder Seite: Zugang merken und Bilder groß anzeigen (base.html.twig).
 */
// Zugang merken, damit eine Homescreen-App ohne Cookies wieder angemeldet werden kann (siehe login.js).
if (document.body.dataset.loginHash) {
    localStorage.setItem('einkauf_hash', document.body.dataset.loginHash);
}

// Bei vielen Listen die aktive in den sichtbaren Bereich der Navigation holen
document.querySelector('.nav-item.active')?.scrollIntoView({ inline: 'center', block: 'nearest' });

function openImageModal(src, alt) {
    const modal = document.getElementById('imageModal');
    const modalImg = document.getElementById('fullImage');
    modal.style.display = 'flex';
    modalImg.src = src;
    modalImg.alt = alt || '';
    history.pushState({imageModalOpen: true}, '');
}

function closeImageModal(fromHistory = false) {
    const modal = document.getElementById('imageModal');
    if (modal) {
        modal.style.display = 'none';
        if (!fromHistory && history.state && history.state.imageModalOpen) {
            history.back();
        }
    }
}

window.addEventListener('popstate', function (event) {
    if (document.getElementById('imageModal') && document.getElementById('imageModal').style.display === 'flex') {
        closeImageModal(true);
    }
});
