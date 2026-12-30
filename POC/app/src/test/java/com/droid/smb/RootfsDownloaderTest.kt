/*
 * DroidSMB - SMB server for Android
 * Copyright (C) 2026  DroidSMB contributors
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.droid.smb

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class RootfsDownloaderTest {
    @get:Rule val temp = TemporaryFolder()
    private val dest by lazy { File(temp.root, RootfsDownloader.FILE_NAME) }
    private val bases = RootfsDownloader.MIRRORS
    private val dirs = listOf("20261217_05%3A24/", "20261218_05:24/", "20261219_05%3a24/")
    private val delaysMs = listOf(17L, 3L, 11L)
    private val archive = ByteArray(200_000) { (it % 227).toByte() }
    private val total = archive.size.toLong()
    private val pages = mutableMapOf<String, Reply>()
    private val calls = Collections.synchronizedList(mutableListOf<Connection>())
    private val failures = mutableListOf<Int>()
    private val status = mutableListOf<String>()
    private val progress = mutableListOf<Pair<Long, Long>>()

    private fun sums(i: Int) = bases[i] + dirs[i] + RootfsDownloader.SUMS_NAME
    private fun file(i: Int) = bases[i] + dirs[i] + RootfsDownloader.FILE_NAME
    private fun transfers() = calls.filter { it.url.path.endsWith(RootfsDownloader.FILE_NAME) }
    private fun checksum(bytes: ByteArray): Reply {
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02X".format(it) }
        return Reply("$hash *rootfs.tar.xz\r\n".toByteArray())
    }

    init {
        bases.forEachIndexed { i, base ->
            val html = """<a href="20260101_01%3A01/"></a><a href='${dirs[i]}'></a>"""
            pages[base] = Reply(html.toByteArray())
            pages[sums(i)] = checksum(archive)
            pages[file(i)] = Reply(archive)
        }
    }

    @Test fun probesConcurrentlyAndChoosesFastestUsableIndex() {
        val result = download(barrier = CountDownLatch(bases.size))
        assertTrue(result.detail, result.ok)
        assertEquals(1, result.mirrorIndex)
        assertEquals(dest, result.file)
        assertArrayEquals(archive, dest.readBytes())
        assertEquals(file(1), transfers().single().url.toString())
        assertTrue(status.any { it.contains(RootfsDownloader.mirrorNames[1]) && it.contains("3 ms") })
        assertTrue(status.last().contains("校验通过"))
        assertEquals(listOf(0L to total, total to total), progress)
        assertTrue(calls.all { it.connectTimeout > 0 && it.readTimeout > 0 && !it.useCaches })
        assertTrue(calls.all { it.getRequestProperty("User-Agent").contains("DroidSMB") })
    }

    @Test fun preferredMirrorFailsVerificationThenFallsBackUsingEachOwnDirectoryAndSums() {
        pages[file(2)] = Reply("corrupted".toByteArray())
        pages[sums(1)] = Reply("${"a".repeat(64)}  rootfs.tar.xz.old".toByteArray())
        val result = download(preferred = 2)
        assertEquals(0, result.mirrorIndex)
        assertEquals(listOf(2, 1), failures)
        assertEquals(listOf(file(2), file(0)), transfers().map { it.url.toString() })
        assertNull(transfers().last().getRequestProperty("Range"))
        assertArrayEquals(archive, dest.readBytes())
    }

    @Test fun badIndexAndUnavailableChecksumsNeverProduceUnverifiedFile() {
        pages[bases[1]] = Reply("login required".toByteArray())
        pages[sums(0)] = Reply(code = 403)
        pages[sums(2)] = Reply("bad hash  rootfs.tar.xz".toByteArray())
        val result = download()
        assertFalse(result.ok)
        assertNull(result.file)
        assertEquals(listOf(1, 2, 0), failures)
        assertTrue(transfers().isEmpty())
        assertFalse(dest.exists())
    }

    @Test fun sameChecksumResumesFromMatchingContentRange() {
        pages[file(1)] = Reply(archive.copyOf(65), length = total)
        pages[file(2)] = Reply(archive.copyOfRange(65, archive.size), 206, range = "bytes 65-${total - 1}/$total")
        assertEquals(2, download().mirrorIndex)
        assertEquals("bytes=65-", transfers().last().getRequestProperty("Range"))
        assertEquals(listOf(0L to total, 65L to total, total to total), progress)
        assertArrayEquals(archive, dest.readBytes())
    }

    @Test fun ignoredRangeTruncatesBeforeWritingAndResetsProgress() {
        pages[file(1)] = Reply(archive.copyOf(65), length = total)
        assertEquals(2, download().mirrorIndex)
        assertEquals("bytes=65-", transfers().last().getRequestProperty("Range"))
        assertEquals(listOf(0L to total, 0L to total, total to total), progress)
        assertArrayEquals(archive, dest.readBytes())
    }

    @Test fun differentChecksumNeverReusesPartialBytes() {
        pages[file(1)] = Reply(archive.copyOf(65), length = total)
        val other = "different build".toByteArray()
        pages[sums(2)] = checksum(other)
        pages[file(2)] = Reply(other)
        assertEquals(2, download().mirrorIndex)
        assertNull(transfers().last().getRequestProperty("Range"))
        assertArrayEquals(other, dest.readBytes())
    }

    @Test fun interruptedSessionSurvivesRetryAndInvalidRangeTriggersOneFreshRequest() {
        pages[file(1)] = Reply(archive.copyOf(65), length = total)
        pages[sums(2)] = Reply(code = 404)
        pages[sums(0)] = Reply(code = 404)
        assertFalse(download().ok)
        assertFalse(dest.exists())
        pages[file(1)] = Reply(code = 416, next = Reply(archive))
        assertTrue(download().ok)
        assertEquals(listOf(null, "bytes=65-", null), transfers().map { it.getRequestProperty("Range") })
        assertArrayEquals(archive, dest.readBytes())
        assertEquals(listOf(dest), temp.root.listFiles()!!.toList())
    }

    // 每条探测协程在建立连接前后读取同一线程上的虚拟时钟，不依赖公网、休眠或调度顺序。
    private fun download(preferred: Int = -1, barrier: CountDownLatch? = null) = runBlocking {
        val clock = ThreadLocal.withInitial { 0L }
        val session = RootfsDownloader.Session(
            dest, { done, total -> progress.add(done to total) }, { status.add(it) }, { i, _ -> failures.add(i) },
            connect = { url ->
                assertEquals("https", url.protocol)
                val key = url.toString()
                val index = bases.indexOf(key)
                if (index >= 0) {
                    barrier?.countDown()
                    if (barrier != null) assertTrue(barrier.await(5, TimeUnit.SECONDS))
                    clock.set(requireNotNull(clock.get()) + delaysMs[index] * 1_000_000)
                }
                val reply = pages.getValue(key)
                reply.next?.let { pages[key] = it }
                Connection(url, reply).also { calls.add(it) }
            },
            nanoTime = { requireNotNull(clock.get()) },
        )
        session.run(preferred).also { assertTrue(calls.all { it.released && !it.streamOpen }) }
    }

    private data class Reply(
        val body: ByteArray = byteArrayOf(),
        val code: Int = 200,
        val length: Long = body.size.toLong(),
        val range: String? = null,
        val next: Reply? = null,
    )

    private class Connection(url: URL, private val reply: Reply) : HttpURLConnection(url) {
        var released = false
        var streamOpen = false
        override fun connect() = Unit
        override fun usingProxy() = false
        override fun disconnect() { released = true }
        override fun getResponseCode() = reply.code
        override fun getContentLengthLong() = reply.length
        override fun getHeaderField(name: String) = if (name == "Content-Range") reply.range else null
        override fun getInputStream(): ByteArrayInputStream {
            streamOpen = true
            return object : ByteArrayInputStream(reply.body) {
                override fun close() { streamOpen = false }
            }
        }
    }
}
