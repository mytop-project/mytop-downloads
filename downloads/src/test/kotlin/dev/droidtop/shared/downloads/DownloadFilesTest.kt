package dev.droidtop.shared.downloads

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DownloadFilesTest {
    private val dir: File = Files.createTempDirectory("download-files").toFile()
    private val data = ByteArray(1000) { it.toByte() }

    @After
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun `an existing name is never replaced`() {
        val games = File(dir, "games").also { it.mkdirs() }
        File(games, "Game.zip").writeText("zip")
        File(games, "Game (2).zip").writeText("zip2")
        assertEquals(File(games, "Game (3).zip"), DownloadFiles.freeName(games, "Game.zip"))
        assertEquals(File(games, "Other.zip"), DownloadFiles.freeName(games, "Other.zip"))
    }

    @Test
    fun `a version folder is never placed over another`() {
        val games = File(dir, "games").also { it.mkdirs() }
        File(games, "v2").mkdirs()
        assertEquals(File(games, "v3"), DownloadFiles.newVersionFolder(games, "v3"))
        listOf("v2", "", "..", "a/b").forEach { name ->
            try {
                DownloadFiles.newVersionFolder(games, name)
                fail("$name must be refused")
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @Test
    fun `a move the volume refuses is a copy that lands whole and then drops the download`() {
        val downloaded = File(dir, "downloads/a.bin").also { it.parentFile.mkdirs(); it.writeBytes(data) }
        val target = File(dir, "sd/bios/a.bin").also { it.parentFile.mkdirs() }
        var renames = 0
        DownloadFiles.moveFile(downloaded, target) { from, to -> if (renames++ == 0) false else from.renameTo(to) }
        assertArrayEquals(data, target.readBytes())
        assertFalse(downloaded.exists())
        assertFalse(File(target.parentFile, ".${target.name}.placing").exists())
    }

    @Test
    fun `a move that cannot be done keeps the download and names the target`() {
        val downloaded = File(dir, "downloads/b.bin").also { it.parentFile.mkdirs(); it.writeBytes(data) }
        val target = File(dir, "sd/bios/b.bin").also { it.parentFile.mkdirs() }
        try {
            DownloadFiles.moveFile(downloaded, target) { _, _ -> false }
            fail("a move with no way in place fails")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.startsWith("the download could not be placed at ${target.absolutePath}"))
        }
        assertTrue(downloaded.exists())
        assertFalse(target.exists())
    }

    @Test
    fun `an archive's stem`() {
        assertNull(DownloadFiles.archiveStem("Game.exe"))
        assertEquals("My Game", DownloadFiles.archiveStem("My Game.RAR"))
    }

    @Test
    fun `only a bencoded dictionary with an info dictionary looks like a torrent`() {
        assertTrue(DownloadFiles.looksLikeTorrent("d8:announce3:url4:infod4:name1:aee".toByteArray()))
        assertFalse(DownloadFiles.looksLikeTorrent("<html>4:infod</html>".toByteArray()))
        assertFalse(DownloadFiles.looksLikeTorrent(ByteArray(0)))
        assertFalse(DownloadFiles.looksLikeTorrent(ByteArray((DownloadFiles.TORRENT_MAX_BYTES + 1).toInt()) { 'd'.code.toByte() }))
        assertTrue(DownloadFiles.looksLikeMetalink("﻿<?xml version=\"1.0\"?><metalink xmlns=\"urn:ietf:params:xml:ns:metalink\"/>".toByteArray()))
        assertFalse(DownloadFiles.looksLikeMetalink("<html></html>".toByteArray()))
    }

    @Test
    fun `the strongest digest given is the one checked`() {
        val md5 = "d41d8cd98f00b204e9800998ecf8427e"
        val sha1 = "da39a3ee5e6b4b0d3255bfef95601890afd80709"
        val sha256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        assertEquals("MD5" to md5, DownloadFiles.strongestDigest(null, null, md5))
        assertEquals("SHA-1" to sha1, DownloadFiles.strongestDigest(null, sha1, md5))
        assertEquals("SHA-256" to sha256, DownloadFiles.strongestDigest(sha256, sha1, md5))
        assertNull(DownloadFiles.strongestDigest(null, null, null))
        val empty = File(dir, "empty.bin").also { it.writeBytes(ByteArray(0)) }
        assertEquals(md5, DownloadFiles.digestHex(empty, "MD5"))
        assertEquals(sha1, DownloadFiles.digestHex(empty, "SHA-1"))
        assertEquals(sha256, DownloadFiles.digestHex(empty, "SHA-256"))
    }

    @Test
    fun `a wrong digest deletes the file and fails and a right one keeps it`() = runBlocking {
        val file = File(dir, "digest.bin").also { it.writeBytes(ByteArray(0)) }
        DownloadFiles.verifyDigest(file, null, null, "D41D8CD98F00B204E9800998ECF8427E")
        assertTrue(file.exists())
        try {
            DownloadFiles.verifyDigest(file, null, null, "00000000000000000000000000000000")
            fail("a wrong digest must fail")
        } catch (e: IllegalStateException) {
            assertEquals(DownloadFiles.DIGEST_MISMATCH, e.message)
        }
        assertFalse(file.exists())
    }
}
