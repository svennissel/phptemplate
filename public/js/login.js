/**
 * Erneute Anmeldung mit dem in localStorage gemerkten Zugang (login.html.twig).
 */
document.addEventListener('DOMContentLoaded', function() {
    const urlParams = new URLSearchParams(window.location.search);
    const hashInUrl = urlParams.get('hash');

    // Wenn kein Hash in der URL ist, aber einer im localStorage, dann diesen nutzen
    if (!hashInUrl) {
        const storedHash = localStorage.getItem('einkauf_hash');
        if (storedHash) {
            window.location.href = 'login.php?hash=' + encodeURIComponent(storedHash);
        }
    }
});
