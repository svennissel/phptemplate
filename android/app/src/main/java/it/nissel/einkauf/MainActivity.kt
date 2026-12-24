package it.nissel.einkauf

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import it.nissel.einkauf.data.Session
import it.nissel.einkauf.sync.accessFromLink
import it.nissel.einkauf.ui.EinkaufTheme
import it.nissel.einkauf.ui.LoginScreen
import it.nissel.einkauf.ui.ProfileScreen
import it.nissel.einkauf.ui.ShoppingRoute
import it.nissel.einkauf.ui.UsersScreen
import it.nissel.einkauf.ui.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Wunsch aus einem Widget: diese Liste zeigen und gegebenenfalls gleich das Eingabefeld öffnen. */
data class ListRequest(val listUuid: String?, val addItem: Boolean)

enum class Screen { Lists, Profile, Users }

class MainActivity : ComponentActivity() {
    /** Bis die Datenbank gelesen ist, bleibt der Startbildschirm stehen. */
    private var ready by mutableStateOf(false)
    private var startSession: Session? = null
    private var listRequest by mutableStateOf<ListRequest?>(null)
    private var loginAccess by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { !ready }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent)
        lifecycleScope.launch {
            startSession = app.store.session.first()
            ready = true
        }
        setContent {
            EinkaufTheme { if (ready) Content() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        // Aus der Übersicht der letzten Apps kommt der alte Intent noch einmal, etwa ein längst benutzter Login-Link.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (intent.action == ACTION_OPEN_LIST) {
            listRequest = ListRequest(intent.getStringExtra(EXTRA_LIST), intent.getBooleanExtra(EXTRA_ADD, false))
        } else if (intent.action == Intent.ACTION_VIEW) {
            loginAccess = intent.dataString?.let { accessFromLink(it, app.api.server) }
        }
    }

    @Composable
    private fun Content() {
        val session by app.store.session.collectAsStateWithLifecycle(startSession)
        val current = session
        if (current == null || current.revoked) {
            LoginScreen(access = loginAccess, revoked = current != null, onDone = { loginAccess = null })
            return
        }

        var screen by rememberSaveable { mutableStateOf(Screen.Lists) }
        LaunchedEffect(listRequest) { if (listRequest != null) screen = Screen.Lists }
        BackHandler(screen != Screen.Lists) { screen = if (screen == Screen.Users) Screen.Profile else Screen.Lists }
        when (screen) {
            Screen.Lists -> ShoppingRoute(current.me, listRequest, { listRequest = null }, openProfile = { screen = Screen.Profile })
            Screen.Profile -> ProfileScreen(current, back = { screen = Screen.Lists }, openUsers = { screen = Screen.Users })
            Screen.Users -> UsersScreen(current, back = { screen = Screen.Profile })
        }

        // Ein fremder Link darf die Anmeldung nicht unbemerkt wechseln.
        val access = loginAccess
        if (access != null && access != current.access) SwitchDialog(access, current.me.name) { loginAccess = null }
        // Der eigene Link ist erledigt. Bliebe er stehen, würde er nach dem Abmelden sofort wieder anmelden.
        LaunchedEffect(access, current.access) { if (access == current.access) loginAccess = null }
    }

    @Composable
    private fun SwitchDialog(access: String, currentName: String, close: () -> Unit) {
        var error by rememberSaveable { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = close,
            title = { Text("Anmeldung wechseln?") },
            text = { Text(error ?: "Du bist als $currentName angemeldet. Mit dem geöffneten Link meldest du dich als andere Person an. Noch nicht übertragene Änderungen gehen dabei verloren.") },
            confirmButton = {
                TextButton({
                    lifecycleScope.launch {
                        try {
                            app.sync.signIn(access)
                            close()
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            error = userMessage(e)
                        }
                    }
                }) { Text("Wechseln") }
            },
            dismissButton = { TextButton(close) { Text("Abbrechen") } },
        )
    }

    companion object {
        private const val ACTION_OPEN_LIST = "it.nissel.einkauf.OPEN_LIST"
        private const val EXTRA_LIST = "list"
        private const val EXTRA_ADD = "add"

        fun openList(context: Context, listUuid: String?, addItem: Boolean): Intent =
            Intent(context, MainActivity::class.java).setAction(ACTION_OPEN_LIST)
                .putExtra(EXTRA_LIST, listUuid).putExtra(EXTRA_ADD, addItem)
    }
}
