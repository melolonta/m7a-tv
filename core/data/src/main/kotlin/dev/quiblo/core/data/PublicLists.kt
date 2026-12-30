package dev.quiblo.core.data

import dev.quiblo.core.model.Channel
import dev.quiblo.core.model.MediaKind

enum class PlaylistMode {
    LIVE, MOVIES, SERIES, MIXED;

    fun classify(channel: Channel): MediaKind = when (this) {
        LIVE -> MediaKind.LIVE
        MOVIES -> MediaKind.VOD
        SERIES -> MediaKind.SERIES
        MIXED -> when {
            episode.containsMatchIn(channel.name) || "/series/" in channel.streamUrl -> MediaKind.SERIES
            movie.containsMatchIn(channel.streamUrl.substringBefore('?').substringBefore('#')) -> MediaKind.VOD
            else -> MediaKind.LIVE
        }
    }

    companion object {
        private val episode = Regex("""(?i)\bS\d{1,3}\s*E\d{1,4}\b""")
        private val movie = Regex("""(?i)/movie/|\.(mp4|mkv|avi|mov|webm|m4v)$""")
    }
}

internal fun missingPublicLists(
    existing: List<String>,
    upgrade: Boolean = false,
): List<Pair<String, String>> {
    val base = "https://iptv-org.github.io/iptv/"
    val defaults = buildList {
        if (!upgrade) add("IPTV-ORG · México" to base + "countries/mx.m3u")
        add("IPTV-ORG · España" to base + "countries/es.m3u")
        add("IPTV-ORG · Español" to base + "languages/spa.m3u")
        if (!upgrade) add("IPTV-ORG · Global" to base + "index.m3u")
    }
    fun key(url: String) = url.trim().substringBefore('#').removePrefix("https://").removePrefix("http://")
    val seen = existing.mapTo(mutableSetOf(), ::key)
    return defaults.filter { (_, url) -> seen.add(key(url)) }
}
