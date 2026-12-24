package it.nissel.einkauf.sync

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val url = Regex("https?://\\S+")
private val access = Regex("[A-Za-z0-9_-]{8,64}")

/** Liest den Zugang aus einem Login-Link, auch wenn er in einer Nachricht steckt. Links anderer Server gelten nicht. */
fun accessFromLink(text: String, server: HttpUrl): String? = url.findAll(text)
    .mapNotNull { it.value.toHttpUrlOrNull() }
    .firstOrNull { it.host == server.host && it.scheme == server.scheme && it.pathSegments.last() == "login.php" }
    ?.queryParameter("hash")
    ?.takeIf(access::matches)
