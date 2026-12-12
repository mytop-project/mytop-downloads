package dev.droidtop.shared.downloads

import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What a finished download needs done to its file, whatever program made it: a name that never replaces what is there,
 * a move that also works across volumes, a check of the digest the source published, and the shape checks for a torrent
 * or a Metalink. Moved here from OniiDroid's `DownloadJobs`, where it sat among the parts that are the program's own
 * (its job center, its argument contract, its folder rules); plain JVM, no Android types.
 */
object DownloadFiles {
    /** The largest torrent or Metalink file a program accepts as one. */
    const val TORRENT_MAX_BYTES = 4L * 1024 * 1024

    /** What a failed digest check says. */
    const val DIGEST_MISMATCH = "the downloaded file does not match its published digest"

    /**
     * [name] in [folder], or the first of "Name (2).ext", "Name (3).ext", ... that is free, so a download never replaces
     * what is there (mytop-project/tracker#355 G5). Throws when 99 copies already exist.
     */
    fun freeName(folder: File, name: String): File {
        val first = File(folder, name)
        if (!first.exists()) return first
        val dot = name.lastIndexOf('.').takeIf { it > 0 && !File(folder, name).isDirectory } ?: name.length
        val stem = name.substring(0, dot)
        val ext = name.substring(dot)
        return (2..99).asSequence().map { File(folder, "$stem ($it)$ext") }.firstOrNull { !it.exists() }
            ?: throw IllegalArgumentException("${first.absolutePath} and 98 copies already exist")
    }

    /** [name] in [games] for an update's new version folder; throws when something of that name is already there. */
    fun newVersionFolder(games: File, name: String): File {
        require(name.isNotBlank() && '/' !in name && name != "." && name != "..") { "the version folder's name is not usable" }
        val folder = File(games, name)
        require(!folder.exists()) { "${folder.absolutePath} already exists; a new version is never placed over another" }
        return folder
    }

    /**
     * Moves [from] to [to], also onto another volume: the downloads area is on the device's shared storage and a game
     * folder is often on an SD card, where a rename cannot go (EXDEV), so a download placed there failed with "could not
     * be placed in the game folder" (RP5, exFAT SD card, a BIOS file, mytop-project/tracker#558). When the rename is
     * refused, the bytes are copied under a hidden name in [to]'s folder, synced, renamed into place on that volume and
     * only then is [from] deleted, so a failure leaves the download where it was and no half file under [to]'s name.
     * Throws with [to]'s path when it cannot be done. [rename] is [File.renameTo] (a test refuses it).
     */
    fun moveFile(from: File, to: File, rename: (File, File) -> Boolean = { a, b -> a.renameTo(b) }) {
        if (rename(from, to)) return
        val folder = to.parentFile ?: throw IllegalStateException("${to.absolutePath} has no folder")
        val staged = File(folder, ".${to.name}.placing")
        try {
            from.inputStream().use { input ->
                FileOutputStream(staged).use { output ->
                    input.copyTo(output, 1 shl 16)
                    output.fd.sync()
                }
            }
            check(staged.length() == from.length()) { "only ${staged.length()} of ${from.length()} bytes were written" }
            check(rename(staged, to)) { "the copy could not be renamed into place" }
        } catch (e: Exception) {
            staged.delete()
            throw IllegalStateException("the download could not be placed at ${to.absolutePath}: ${e.message ?: e.javaClass.simpleName}", e)
        }
        from.delete()
    }

    /** The name of an archive less its extension, or null when [name] is not a zip, 7z or rar file. */
    fun archiveStem(name: String): String? =
        Regex("(?i)^(.+)\\.(zip|7z|rar)$").matchEntire(name)?.groupValues?.get(1)

    /** Whether [bytes] can be a Metalink: within [TORRENT_MAX_BYTES], XML naming the Metalink namespace near its start. */
    fun looksLikeMetalink(bytes: ByteArray): Boolean {
        if (bytes.isEmpty() || bytes.size > TORRENT_MAX_BYTES) return false
        val head = String(bytes, 0, minOf(bytes.size, 4096), Charsets.UTF_8).trimStart('﻿', ' ', '\n', '\r', '\t')
        return head.startsWith("<") && head.contains("metalink", ignoreCase = true)
    }

    /**
     * Whether [bytes] can be a `.torrent`: within [TORRENT_MAX_BYTES], a bencoded dictionary with an `info` dictionary.
     * A check of its shape only; the engine reads the rest.
     */
    fun looksLikeTorrent(bytes: ByteArray): Boolean =
        bytes.size in 1..TORRENT_MAX_BYTES && bytes[0] == 'd'.code.toByte() && String(bytes, Charsets.ISO_8859_1).contains("4:infod")

    /** The java.security algorithm and the expected hex of the strongest digest given (SHA-256, then SHA-1, then MD5); null when none is. */
    fun strongestDigest(sha256: String?, sha1: String?, md5: String?): Pair<String, String>? = when {
        sha256 != null -> "SHA-256" to sha256
        sha1 != null -> "SHA-1" to sha1
        md5 != null -> "MD5" to md5
        else -> null
    }

    /** [file]'s digest by [algorithm] (a java.security name), as lower-case hex. */
    fun digestHex(file: File, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm)
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Checks [file] against the strongest digest given; a mismatch deletes the file and throws [IllegalStateException]
     * with [DIGEST_MISMATCH]. Nothing is checked when no digest is given.
     */
    suspend fun verifyDigest(file: File, sha256: String?, sha1: String?, md5: String?) {
        val (algorithm, expected) = strongestDigest(sha256, sha1, md5) ?: return
        val actual = withContext(Dispatchers.IO) { digestHex(file, algorithm) }
        if (!actual.equals(expected, ignoreCase = true)) {
            withContext(Dispatchers.IO) { file.delete() }
            throw IllegalStateException(DIGEST_MISMATCH)
        }
    }
}
