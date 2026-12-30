package it.nissel.einkauf.sync

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import it.nissel.einkauf.data.Catalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
data class SyncRequest(
    @SerialName("known_state") val knownState: String?,
    val operations: List<OperationDto>,
    @SerialName("known_catalogs") val knownCatalogs: String? = null,
)

@Serializable
data class OperationDto(@SerialName("op_id") val opId: String, val action: String, val data: OperationData)

@Serializable
data class OperationData(
    @SerialName("list_uuid") val listUuid: String? = null,
    @SerialName("item_uuid") val itemUuid: String? = null,
    val name: String? = null,
    val amount: Int? = null,
    val delta: Int? = null,
    val catalog: String? = null,
)

@Serializable
data class SyncResponse(val results: List<OperationResult>, val state: String, val snapshot: Snapshot? = null)

@Serializable
data class OperationResult(
    @SerialName("op_id") val opId: String?,
    val status: String,
    @SerialName("item_uuid") val itemUuid: String? = null,
) {
    companion object {
        const val MERGED = "merged"
        const val REJECTED = "rejected"
    }
}

@Serializable
data class Snapshot(
    val me: Me,
    val lists: List<ListDto>,
    val items: List<ItemDto>,
    val users: List<UserDto>,
    val suggestions: List<SuggestionDto>,
    /** Fehlt, wenn sich die Kataloge seit [catalogState] nicht geändert haben. */
    val catalogs: List<Catalog>? = null,
    @SerialName("catalog_state") val catalogState: String? = null,
)

@Serializable
data class Me(val id: Int, val name: String, @SerialName("is_admin") val isAdmin: Boolean, val image: String? = null)

@Serializable
data class ListDto(val uuid: String, val name: String, val catalog: String? = null)

@Serializable
data class ItemDto(
    val uuid: String,
    @SerialName("list_uuid") val listUuid: String,
    val name: String,
    val amount: Int,
    @SerialName("user_id") val userId: Int? = null,
)

@Serializable
data class UserDto(val id: Int, val name: String, val image: String? = null)

@Serializable
data class SuggestionDto(
    @SerialName("list_uuid") val listUuid: String,
    val name: String,
    val count: Int,
    @SerialName("last_added") val lastAdded: Long,
)

@Serializable
data class Profile(
    val id: Int,
    val name: String,
    @SerialName("is_admin") val isAdmin: Boolean,
    val image: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("login_url") val loginUrl: String,
)

@Serializable
data class ManagedUser(
    val id: Int,
    val name: String,
    @SerialName("is_admin") val isAdmin: Boolean,
    val image: String? = null,
    @SerialName("login_url") val loginUrl: String,
)

@Serializable
private data class ManagedUsers(val users: List<ManagedUser>)

@Serializable
private data class UserAction(
    val action: String,
    val id: Int? = null,
    val name: String? = null,
    @SerialName("is_admin") val isAdmin: Boolean? = null,
)

/** Veröffentlichte Fassung der App, erzeugt von ./dev android-release. */
@Serializable
data class Release(val versionCode: Int, val versionName: String, val file: String, val sha256: String, val notes: String = "")

/** Der Login-Link gilt nicht (mehr). */
class InvalidAccess : Exception("Dieser Zugang ist nicht mehr gültig.")

/** Der Server lehnt die Eingabe ab; die Meldung ist für Benutzer gedacht. */
class RequestRejected(message: String) : Exception(message)

/** Anbindung an api/v1/. Kein Netz und unbrauchbare Antworten kommen als [IOException]. */
class Api(val server: HttpUrl, private val client: OkHttpClient = defaultClient()) {

    /** @param device Kennung für Push. Der Server merkt sie sich und weckt dieses Gerät nicht für eigene Änderungen. */
    suspend fun sync(access: String, request: SyncRequest, device: String? = null): SyncResponse =
        call(access, "api/v1/sync.php", json.encodeToString(request).toRequestBody(JSON_TYPE), device)

    suspend fun profile(access: String): Profile = call(access, "api/v1/profile.php")

    suspend fun uploadImage(access: String, image: ByteArray): Profile = call(
        access,
        "api/v1/profile.php",
        MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("profile_image", "bild.jpg", image.toRequestBody("image/jpeg".toMediaType()))
            .build(),
    )

    suspend fun users(access: String): List<ManagedUser> = call<ManagedUsers>(access, "api/v1/users.php").users

    suspend fun saveUser(access: String, id: Int?, name: String, isAdmin: Boolean): List<ManagedUser> =
        changeUsers(access, UserAction("save", id, name, isAdmin))

    suspend fun deleteUser(access: String, id: Int): List<ManagedUser> = changeUsers(access, UserAction("delete", id))

    private suspend fun changeUsers(access: String, action: UserAction): List<ManagedUser> =
        call<ManagedUsers>(access, "api/v1/users.php", json.encodeToString(action).toRequestBody(JSON_TYPE)).users

    suspend fun latestRelease(): Release = call(null, "app/version.json")

    suspend fun download(path: String, target: File) = io {
        client.newCall(Request.Builder().url(resolve(path)).build()).execute().use { response ->
            if (response.code != 200) throw IOException("Status ${response.code}")
            target.outputStream().use { response.body.byteStream().copyTo(it) }
        }
    }

    fun imageUrl(image: String): String = resolve("uploads/logos/$image").toString()

    fun productPhotoUrl(photo: String): String = resolve("uploads/katalog/$photo").toString()

    private fun resolve(path: String): HttpUrl {
        val url = server.resolve(path) ?: throw IOException("Ungültiger Pfad")
        // Ein Pfad aus einer Antwort darf nie auf einen anderen Server führen.
        if (url.host != server.host || url.scheme != server.scheme) throw IOException("Fremder Server")
        return url
    }

    private suspend inline fun <reified T> call(access: String?, path: String, body: RequestBody? = null, device: String? = null): T {
        val text = io { execute(access, path, body, device) }
        return try {
            json.decodeFromString<T>(text)
        } catch (e: SerializationException) {
            throw IOException("Unerwartete Antwort", e)
        }
    }

    private fun execute(access: String?, path: String, body: RequestBody?, device: String?): String {
        val request = Request.Builder().url(resolve(path)).apply {
            if (access != null) header("X-Einkauf-Zugang", access)
            if (device != null) header("X-Einkauf-Geraet", device)
            if (body != null) post(body)
        }.build()
        return client.newCall(request).execute().use { response ->
            val text = response.body.string()
            when (response.code) {
                200 -> text
                // Ein öffentliches WLAN kann auch 401 liefern. Nur die Antwort unseres Servers meldet ab.
                401 -> if (errorMessage(text) != null) throw InvalidAccess() else throw IOException("Status 401")
                403, 422 -> throw errorMessage(text)?.let(::RequestRejected) ?: IOException("Status ${response.code}")
                else -> throw IOException("Status ${response.code}")
            }
        }
    }

    private fun errorMessage(text: String): String? =
        runCatching { json.decodeFromString<JsonObject>(text)["error"]?.jsonPrimitive?.content }.getOrNull()

    private suspend fun <T> io(block: () -> T): T = runInterruptible(Dispatchers.IO, block)

    companion object {
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
        private val JSON_TYPE = "application/json".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()
    }
}
