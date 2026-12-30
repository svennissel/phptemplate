package it.nissel.einkauf.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import it.nissel.einkauf.R
import it.nissel.einkauf.app
import it.nissel.einkauf.data.Session
import it.nissel.einkauf.sync.ManagedUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Serveraktionen der Benutzerverwaltung. Jede liefert die neue Liste. */
interface UserActions {
    suspend fun load(): List<ManagedUser>
    suspend fun save(id: Int?, name: String, isAdmin: Boolean): List<ManagedUser>
    suspend fun delete(id: Int): List<ManagedUser>
    fun share(user: ManagedUser)
}

@Composable
fun UsersScreen(session: Session, back: () -> Unit) {
    val context = LocalContext.current
    val api = context.app.api
    val actions = remember(session.access) {
        object : UserActions {
            override suspend fun load() = api.users(session.access)
            override suspend fun save(id: Int?, name: String, isAdmin: Boolean) =
                api.saveUser(session.access, id, name, isAdmin).also { context.app.sync.request() }
            override suspend fun delete(id: Int) = api.deleteUser(session.access, id).also { context.app.sync.request() }
            override fun share(user: ManagedUser) = shareLogin(context, user.name, user.loginUrl)
        }
    }
    UserAdministration(session.me.id, actions, back)
}

/** Braucht eine Verbindung: Ohne Netz ist die Liste leer und ein Hinweis erscheint. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserAdministration(ownId: Int, actions: UserActions, back: () -> Unit) {
    val scope = rememberCoroutineScope()
    var users by remember { mutableStateOf<List<ManagedUser>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(true) }
    var create by remember { mutableStateOf(false) }
    var edited by remember { mutableStateOf<ManagedUser?>(null) }
    var deleted by remember { mutableStateOf<ManagedUser?>(null) }

    suspend fun run(action: suspend () -> List<ManagedUser>): Boolean {
        busy = true
        error = null
        return try {
            users = action()
            true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            error = userMessage(e)
            false
        } finally {
            busy = false
        }
    }
    LaunchedEffect(Unit) { run(actions::load) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Benutzer") },
                navigationIcon = { IconButton(back) { Icon(painterResource(R.drawable.ic_back), "Zurück") } },
                actions = {
                    IconButton({ create = true }, enabled = users != null) { Icon(painterResource(R.drawable.ic_add), "Benutzer anlegen") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            error?.let {
                Text(it, Modifier.padding(16.dp), MaterialTheme.colorScheme.error)
                if (users == null) TextButton({ scope.launch { run(actions::load) } }) { Text("Erneut versuchen") }
            }
            LazyColumn {
                items(users.orEmpty(), key = { it.id }) { user ->
                    ListItem(
                        headlineContent = { Text(user.name) },
                        supportingContent = if (user.isAdmin) ({ Text("Admin") }) else null,
                        leadingContent = { Avatar(user.name, user.image, 40.dp) },
                        trailingContent = {
                            IconButton({ actions.share(user) }) { Icon(painterResource(R.drawable.ic_share), "Login-Link von ${user.name} teilen") }
                        },
                        modifier = Modifier.clickable(onClickLabel = "Bearbeiten") { edited = user }.animateItem(),
                    )
                }
            }
        }
    }

    if (create || edited != null) {
        val user = edited
        UserDialog(
            user = user,
            canDelete = user != null && user.id != ownId,
            close = {
                create = false
                edited = null
            },
            save = { name, isAdmin ->
                create = false
                edited = null
                scope.launch { run { actions.save(user?.id, name, isAdmin) } }
            },
            delete = {
                deleted = user
                edited = null
            },
        )
    }
    deleted?.let { user ->
        AlertDialog(
            onDismissRequest = { deleted = null },
            title = { Text("${user.name} löschen?") },
            text = { Text("Der Login-Link funktioniert danach nicht mehr. Einträge auf den Einkaufzetteln bleiben erhalten.") },
            confirmButton = {
                TextButton({
                    deleted = null
                    scope.launch { run { actions.delete(user.id) } }
                }) { Text("Benutzer löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton({ deleted = null }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun UserDialog(user: ManagedUser?, canDelete: Boolean, close: () -> Unit, save: (String, Boolean) -> Unit, delete: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(user?.name.orEmpty()) }
    var isAdmin by rememberSaveable { mutableStateOf(user?.isAdmin ?: false) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (user == null) "Benutzer anlegen" else "Benutzer bearbeiten") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(MAX_USER_NAME) }, label = { Text("Name") }, singleLine = true)
                Row(Modifier.fillMaxWidth().toggleable(isAdmin, role = Role.Checkbox) { isAdmin = it }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(isAdmin, null, Modifier.padding(12.dp))
                    Text("Darf Benutzer verwalten und Einkaufzettel löschen")
                }
                if (canDelete) TextButton(delete) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton({ save(name, isAdmin) }, enabled = name.isNotBlank()) { Text("Speichern") } },
        dismissButton = { TextButton(close) { Text("Abbrechen") } },
    )
}

private const val MAX_USER_NAME = 120
