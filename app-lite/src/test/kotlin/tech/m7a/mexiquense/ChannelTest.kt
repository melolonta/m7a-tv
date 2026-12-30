package tech.m7a.mexiquense

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ChannelTest {
    private val target = """#EXTINF:-1 tvg-id="MexiquenseTV.mx@SD" group-title="General",Mexiquense TV"""

    @Test fun selectsOnlyExactChannel() {
        val lines = sequenceOf(
            "#EXTM3U", target.replace("MexiquenseTV", "AMXNoticias"), "https://example.org/other.m3u8",
            target, "#EXTVLCOPT:sample", "", " https://example.org/live.m3u8?token=demo ",
        )
        assertEquals("https://example.org/live.m3u8?token=demo", Channel.find(lines))
    }

    @Test fun neverBorrowsNextChannel() {
        assertNull(Channel.find(sequenceOf(target, "#EXTINF:-1,Other", Channel.DEFAULT)))
    }

    @Test fun rejectsInvalidSources() {
        for (bad in listOf("http://example.org/live.m3u8", "file:///etc", "https://example.org/index.html", "broken")) {
            assertNull(Channel.find(sequenceOf(target, bad)))
        }
    }

    @Test fun keepsDefaultWhenMissing() {
        assertNull(Channel.find(emptySequence()))
        assertEquals(Channel.DEFAULT, Channel.find(sequenceOf(target, Channel.DEFAULT)))
    }

    @Test fun backoffIsBounded() {
        assertEquals(listOf(2, 4, 8, 16, 30, 30, 30), (0..6).map(Channel::retrySeconds))
    }
}
