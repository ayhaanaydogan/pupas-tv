package tv.own.owntv.features.weblink

import java.net.URI

/** What kind of media request a page made. HLS/DASH win over a plain MP4 (pages often preload a trailer). */
enum class SniffKind { HLS, DASH, MP4 }

/** A media URL a page asked for, with the request headers the player must repeat to be accepted. */
data class SniffedStream(val url: String, val kind: SniffKind, val headers: Map<String, String>)

/** Classifies a request URL by its path extension; null when it is not a playable media manifest/file. */
internal fun classifyMediaUrl(url: String): SniffKind? {
    val path = url.substringBefore('#').substringBefore('?').lowercase()
    return when {
        path.endsWith(".m3u8") -> SniffKind.HLS
        path.endsWith(".mpd") -> SniffKind.DASH
        path.endsWith(".mp4") -> SniffKind.MP4
        else -> null
    }
}

private val AD_HINTS = listOf("doubleclick", "googlesyndication", "/ads/", "/ad/", "preroll", "adserver", "imasdk")

/** Ad-network media (pre-roll clips) must not be mistaken for the film. */
internal fun isLikelyAd(url: String): Boolean = url.lowercase().let { u -> AD_HINTS.any { it in u } }

/** `scheme://host[:port]` of [url], or null when it has no host. */
internal fun originOf(url: String): String? = runCatching {
    val u = URI(url)
    val scheme = u.scheme ?: return null
    val host = u.host ?: return null
    scheme + "://" + host + if (u.port != -1) ":" + u.port else ""
}.getOrNull()

/**
 * The headers the player sends: the User-Agent the page's engine used, the Referer/Origin the page's own
 * request carried (the page URL when it had none), and the cookies the engine holds for the stream host
 * (the Cloudflare clearance, a session token).
 */
internal fun playbackHeaders(pageUrl: String, request: Map<String, String>, userAgent: String, cookie: String?): Map<String, String> {
    fun h(name: String) = request.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.takeIf { it.isNotBlank() }
    val referer = h("Referer") ?: pageUrl
    val out = LinkedHashMap<String, String>(4)
    out["User-Agent"] = userAgent
    out["Referer"] = referer
    (h("Origin") ?: originOf(referer))?.let { out["Origin"] = it }
    (cookie?.takeIf { it.isNotBlank() } ?: h("Cookie"))?.let { out["Cookie"] = it }
    return out
}

/** Turns what the user typed into an http(s) URL, or null when it cannot be one. */
internal fun normalizeLink(input: String): String? {
    val text = input.trim()
    if (text.isEmpty() || text.any { it.isWhitespace() }) return null
    val withScheme = if ("://" in text) text else "https://$text"
    val uri = runCatching { URI(withScheme) }.getOrNull() ?: return null
    if (uri.scheme?.lowercase() !in setOf("http", "https")) return null
    val host = uri.host ?: return null
    return if ('.' in host || host == "localhost") withScheme else null
}
