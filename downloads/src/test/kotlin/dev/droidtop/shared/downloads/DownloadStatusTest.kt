package dev.droidtop.shared.downloads

import org.junit.Assert.assertEquals
import org.junit.Test

/** The status type is plain data; parsing the engine's JSON into it is the Android module's (it uses org.json). */
class DownloadStatusTest {
    @Test
    fun `optional lists default to empty`() {
        val status = DownloadStatus("g", "active", 0, 0, 0, 0, 0, 0, emptyList(), listOf(DownloadFile("/x", 1, 0, true)), "")
        assertEquals(emptyList<String>(), status.files.single().uris)
        assertEquals(emptyList<String>(), status.announceList)
    }

    @Test
    fun `event codes are libaria2's`() {
        assertEquals(EngineEvent.COMPLETE, EngineEvent.of(4))
        assertEquals(null, EngineEvent.of(99))
    }
}
