package it.nissel.einkauf.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import it.nissel.einkauf.app
import it.nissel.einkauf.sync.InvalidAccess
import it.nissel.einkauf.sync.RequestRejected
import it.nissel.einkauf.sync.accessFromLink
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Verständlicher Text für Fehler bei Aktionen, die eine Verbindung brauchen. */
fun userMessage(e: Exception): String = when (e) {
    is InvalidAccess, is RequestRejected -> e.message!!
    is IOException -> "Keine Verbindung zum Server. Bitte später noch einmal versuchen."
    else -> "Das hat leider nicht geklappt."
}

/** Anmeldung mit dem persönlichen Link: angetippt ([access]) oder eingefügt. */
@Composable
fun LoginScreen(access: String?, revoked: Boolean, onDone: () -> Unit) {
    val app = LocalContext.current.app
    val scope = rememberCoroutineScope()
    var link by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable {
        mutableStateOf(if (revoked) "Dein Zugang ist nicht mehr gültig. Bitte öffne deinen neuen Login-Link." else null)
    }

    suspend fun signIn(value: String) {
        busy = true
        error = null
        try {
            app.sync.signIn(value)
            onDone()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            error = userMessage(e)
        } finally {
            busy = false
        }
    }

    fun submit() {
        val value = accessFromLink(link, app.api.server)
        if (value == null) error = "Das ist kein gültiger Login-Link." else scope.launch { signIn(value) }
    }

    LaunchedEffect(access) { if (access != null) signIn(access) }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
            Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
        ) {
            Text("Einkauf", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
            Text(
                "Tippe deinen persönlichen Login-Link an oder füge ihn hier ein.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            OutlinedTextField(
                link,
                { link = it },
                Modifier.fillMaxWidth(),
                label = { Text("Login-Link") },
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { submit() }),
            )
            Button(::submit, Modifier.fillMaxWidth(), enabled = !busy && link.isNotBlank()) {
                Text(if (busy) "Anmelden …" else "Anmelden")
            }
        }
    }
}
