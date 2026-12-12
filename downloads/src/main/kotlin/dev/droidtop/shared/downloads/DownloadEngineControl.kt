package dev.droidtop.shared.downloads

/**
 * What a program can ask of a download engine, whatever runs it: aria2 in an isolated process on Android, aria2 or
 * another engine on a desktop. Platform-neutral: the Android implementation (the service, the broker, the native
 * build) lives in mytop-android, and this library never names it. A call that the engine refuses, or cannot reach,
 * throws; the `Int` answers are the engine's own result codes (0 is success).
 */
interface DownloadEngineControl {
    /** Adds [request]; returns its gid. */
    fun add(request: DownloadRequest): String

    fun pause(gid: String, force: Boolean = false): Int
    fun resume(gid: String): Int
    fun remove(gid: String, force: Boolean = false): Int

    /** Changes one download's options; [EngineConfig.perDownload] says which the engine accepts. */
    fun changeOption(gid: String, options: Map<String, String>): Int

    /** Changes the session's options; [EngineConfig.globalChange] says which the engine accepts. */
    fun changeGlobalOption(options: Map<String, String>): Int

    /** One download's state, or null when the engine does not know it. */
    fun status(gid: String): DownloadStatus?

    /** Every active, waiting or paused download. */
    fun active(): List<String>
}

/** Bytes per second across every download, 0 for no limit. */
fun DownloadEngineControl.setGlobalLimits(downloadBytesPerSecond: Long = 0, uploadBytesPerSecond: Long = 0, concurrent: Int? = null): Int =
    changeGlobalOption(
        buildMap {
            put("max-overall-download-limit", downloadBytesPerSecond.toString())
            put("max-overall-upload-limit", uploadBytesPerSecond.toString())
            concurrent?.let { put("max-concurrent-downloads", it.toString()) }
        },
    )

/** Bytes per second for one download, 0 for no limit. */
fun DownloadEngineControl.setLimits(gid: String, downloadBytesPerSecond: Long = 0, uploadBytesPerSecond: Long = 0): Int =
    changeOption(gid, mapOf("max-download-limit" to downloadBytesPerSecond.toString(), "max-upload-limit" to uploadBytesPerSecond.toString()))
