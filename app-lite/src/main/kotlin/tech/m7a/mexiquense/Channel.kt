package tech.m7a.mexiquense

import java.net.URI

internal object Channel {
    const val DEFAULT = "https://5e50264bd6766.streamlock.net/mexiquense/videomexiquense/playlist.m3u8"
    const val DIRECTORY = "https://iptv-org.github.io/iptv/countries/mx.m3u"
    private val channelId = Regex("""(?:^|\s)tvg-id="MexiquenseTV\.mx@SD"(?:\s|,|$)""")

    fun valid(url: String): Boolean = runCatching {
        val uri = URI(url)
        uri.scheme == "https" && uri.host != null && uri.userInfo == null &&
            uri.path.endsWith(".m3u8", ignoreCase = true)
    }.getOrDefault(false)

    fun find(lines: Sequence<String>): String? {
        var wanted = false
        for (raw in lines) {
            val line = raw.trim()
            when {
                line.startsWith("#EXTINF:") -> wanted = channelId.containsMatchIn(line)
                line.isEmpty() || line.startsWith("#") -> continue
                wanted && valid(line) -> return line
                else -> wanted = false
            }
        }
        return null
    }

    fun retrySeconds(attempt: Int): Int = (2 shl attempt.coerceIn(0, 4)).coerceAtMost(30)
}
