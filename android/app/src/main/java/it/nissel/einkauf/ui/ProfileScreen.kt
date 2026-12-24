package it.nissel.einkauf.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.nissel.einkauf.BuildConfig
import it.nissel.einkauf.R
import it.nissel.einkauf.app
import it.nissel.einkauf.data.Session
import it.nissel.einkauf.sync.Profile
import it.nissel.einkauf.update.UpdateState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Öffnet das Teilen-Menü mit einem Login-Link. */
fun shareLogin(context: Context, name: String, url: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
    context.startActivity(Intent.createChooser(send, "Login-Link von $name teilen"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(session: Session, back: () -> Unit, openUsers: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf<Profile?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var picked by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pendingAtSignOut by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(session.access) {
        try {
            profile = app.api.profile(session.access)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            error = userMessage(e)
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked = it }

    picked?.let { uri ->
        CropScreen(uri, close = { picked = null }) { image ->
            profile = app.api.uploadImage(session.access, image)
            app.sync.request()
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Profil") },
                navigationIcon = { IconButton(back) { Icon(painterResource(R.drawable.ic_back), "Zurück") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            Arrangement.spacedBy(16.dp),
            Alignment.CenterHorizontally,
        ) {
            val loaded = profile
            Avatar(
                session.me.name,
                loaded?.image ?: session.me.image,
                128.dp,
                Modifier.clip(CircleShape).clickable(enabled = loaded != null, onClickLabel = "Bild ändern") {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
            Text(session.me.name, style = MaterialTheme.typography.headlineSmall)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            // Diese Aktionen brauchen eine Verbindung.
            OutlinedButton(
                { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                Modifier.fillMaxWidth(),
                enabled = loaded != null,
            ) { Text("Profilbild ändern") }
            OutlinedButton({ shareLogin(context, session.me.name, loaded!!.loginUrl) }, Modifier.fillMaxWidth(), enabled = loaded != null) {
                Text("Meinen Login-Link teilen")
            }
            if (session.me.isAdmin) OutlinedButton(openUsers, Modifier.fillMaxWidth()) { Text("Benutzer verwalten") }

            UpdateCard()

            TextButton({ scope.launch { pendingAtSignOut = app.store.pendingCount.first() } }) { Text("Abmelden") }
        }
    }

    pendingAtSignOut?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingAtSignOut = null },
            title = { Text("Abmelden?") },
            text = {
                Text(
                    if (pending > 0) "Achtung: $pending Änderungen sind noch nicht übertragen und gehen verloren."
                    else "Zum erneuten Anmelden brauchst du deinen Login-Link.",
                )
            },
            confirmButton = { TextButton({ app.scope.launch { app.sync.signOut() } }) { Text("Abmelden") } },
            dismissButton = { TextButton({ pendingAtSignOut = null }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun UpdateCard() {
    val context = LocalContext.current
    val app = context.app
    val state by app.updater.state.collectAsStateWithLifecycle()
    // Ohne Erlaubnis für Benachrichtigungen bliebe eine nötige Bestätigung im Hintergrund unbemerkt.
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        app.scope.launch { app.updater.install() }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (app.updater.mayInstall()) app.scope.launch { app.updater.install() }
    }

    fun install() {
        if (!app.updater.mayInstall()) {
            permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()))
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            app.scope.launch { app.updater.install() }
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
            when (val current = state) {
                UpdateState.Current -> Text("Die App ist aktuell.")
                UpdateState.Checking -> Text("Suche nach Updates …")
                is UpdateState.Available -> Text("Version ${current.release.versionName} ist verfügbar.")
                is UpdateState.Downloading -> Text("Version ${current.release.versionName} wird geladen …")
                is UpdateState.Ready -> {
                    Text("Version ${current.release.versionName} ist bereit.")
                    if (current.release.notes.isNotBlank()) Text(current.release.notes, style = MaterialTheme.typography.bodySmall)
                    if (!app.updater.mayInstall()) {
                        Text("Beim ersten Mal fragt Android, ob Einkauf Apps installieren darf. Danach laufen Updates von allein.", style = MaterialTheme.typography.bodySmall)
                    }
                }
                is UpdateState.Failed -> Text(current.message, color = MaterialTheme.colorScheme.error)
            }
            when (state) {
                is UpdateState.Ready -> Button(::install) { Text("Jetzt installieren") }
                is UpdateState.Available -> Button({ app.scope.launch { app.updater.check(force = true) } }) { Text("Herunterladen") }
                UpdateState.Checking, is UpdateState.Downloading -> Unit
                else -> TextButton({ app.scope.launch { app.updater.check(force = true) } }) { Text("Nach Update suchen") }
            }
        }
    }
}
