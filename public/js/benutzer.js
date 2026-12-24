/**
 * Dialog zum Anlegen und Bearbeiten von Benutzern (user_edit_modal.html.twig).
 */
const userModal = document.getElementById('userModal');

function openAddUserDialog() {
    document.getElementById('modal-title').innerText = 'Benutzer hinzufügen';
    document.getElementById('user-id').value = '';
    document.getElementById('user-name').value = '';
    document.getElementById('user-is_admin').checked = false;
    document.getElementById('login-url-container').style.display = 'none';
    document.getElementById('delete-container').style.display = 'none';

    openModal();
}

function openEditDialog(user) {
    document.getElementById('modal-title').innerText = 'Benutzer bearbeiten';
    document.getElementById('user-id').value = user.id;
    document.getElementById('user-name').value = user.name;
    document.getElementById('user-login-url').value = userModal.dataset.loginBaseUrl + encodeURIComponent(user.hash);
    document.getElementById('user-is_admin').checked = user.is_admin == 1;
    document.getElementById('login-url-container').style.display = 'block';

    // Delete button only if not self
    if (user.id == Number(userModal.dataset.currentUserId)) {
        document.getElementById('delete-container').style.display = 'none';
    } else {
        document.getElementById('delete-container').style.display = 'block';
    }

    // Reset copy icon
    const iconBtn = document.getElementById('copy-icon-btn');
    if (iconBtn) {
        iconBtn.classList.remove('copied');
    }

    openModal();
}

function openModal() {
    document.getElementById('userModal').style.display = 'flex';
    // Push state to history so back button can close the modal
    history.pushState({modalOpen: true}, '');
}

function closeUserModal(fromHistory = false) {
    document.getElementById('userModal').style.display = 'none';
    if (!fromHistory && history.state && history.state.modalOpen) {
        history.back();
    }
}
// Schließen bei Klick außerhalb
window.onclick = function(event) {
    let modal = document.getElementById('userModal');
    if (event.target == modal) {
        closeUserModal();
    }
}
// Handle back button
window.onpopstate = function(event) {
    if (document.getElementById('userModal').style.display === 'flex') {
        closeUserModal(true);
    }
};
