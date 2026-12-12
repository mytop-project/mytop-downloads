package dev.droidtop.shared.downloads

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadEngineControlTest {
    /** Records the option changes the limit helpers make. */
    private class Recorder : DownloadEngineControl {
        val global = mutableListOf<Map<String, String>>()
        val perDownload = mutableListOf<Pair<String, Map<String, String>>>()
        override fun add(request: DownloadRequest) = "gid"
        override fun pause(gid: String, force: Boolean) = 0
        override fun resume(gid: String) = 0
        override fun remove(gid: String, force: Boolean) = 0
        override fun changeOption(gid: String, options: Map<String, String>): Int { perDownload += gid to options; return 0 }
        override fun changeGlobalOption(options: Map<String, String>): Int { global += options; return 0 }
        override fun status(gid: String): DownloadStatus? = null
        override fun active(): List<String> = emptyList()
    }

    @Test
    fun `global limits are bytes per second and concurrency is optional`() {
        val engine = Recorder()
        engine.setGlobalLimits(downloadBytesPerSecond = 1000, uploadBytesPerSecond = 0)
        engine.setGlobalLimits(concurrent = 2)
        assertEquals(mapOf("max-overall-download-limit" to "1000", "max-overall-upload-limit" to "0"), engine.global[0])
        assertEquals("2", engine.global[1]["max-concurrent-downloads"])
    }

    @Test
    fun `one download's limits go to that download`() {
        val engine = Recorder()
        engine.setLimits("g1", downloadBytesPerSecond = 5)
        assertEquals("g1" to mapOf("max-download-limit" to "5", "max-upload-limit" to "0"), engine.perDownload.single())
    }

    @Test
    fun `a download request needs its URIs or its metadata`() {
        assertEquals(DownloadKind.TORRENT, DownloadRequest(DownloadKind.URI, uris = listOf("magnet:?xt=urn:btih:00")).effectiveKind)
        val rejected = runCatching { DownloadRequest(DownloadKind.URI) }.exceptionOrNull()
        assertEquals(IllegalArgumentException::class, rejected?.let { it::class })
    }
}
