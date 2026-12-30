/*
 * DroidSMB - SMB server for Android
 * Copyright (C) 2026  DroidSMB contributors
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, see <https://www.gnu.org/licenses/old-licenses/gpl-2.0.html>
 */
package com.droid.smb

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** OOBE 由用户从镜像下载 Debian rootfs，不随 App 打包分发。 */
object RootfsDownloader {
    // 索引会存入偏好设置，已有项不要重排。
    private val mirrors = listOf(
        "清华 TUNA" to "https://mirrors.tuna.tsinghua.edu.cn/lxc-images/images/debian/bookworm/arm64/default/",
        "阿里云" to "https://mirrors.aliyun.com/lxc-images/images/debian/bookworm/arm64/default/",
        "中科大 USTC" to "https://mirrors.ustc.edu.cn/lxc-images/images/debian/bookworm/arm64/default/",
    )
    val MIRRORS = mirrors.map { it.second }
    val mirrorNames: List<String> = mirrors.map { it.first }
    const val FILE_NAME = "rootfs.tar.xz"
    const val SUMS_NAME = "SHA256SUMS"
    private const val UA = "Mozilla/5.0 (Linux; Android 14) DroidSMB/0.1a"
    private val directory = Regex("""href\s*=\s*["'](?:\./)?(\d{8}_\d{2}(?:%3A|:)\d{2}/)["']""", RegexOption.IGNORE_CASE)
    private val checksum = Regex("""^([0-9a-fA-F]{64})[ \t]+\*?(?:\./)?${Regex.escape(FILE_NAME)}[ \t]*$""")
    private val contentRange = Regex("""bytes (\d+)-(\d+)/(\d+|\*)""", RegexOption.IGNORE_CASE)

    data class Result(val ok: Boolean, val file: File?, val detail: String, val mirrorIndex: Int = -1)
    private data class Probe(val index: Int, val dir: String, val elapsedNs: Long)

    /** -1 自动选最快可用源；指定镜像失败后仍按延迟回退。回调在 IO 线程串行执行。 */
    suspend fun download(
        preferredIndex: Int,
        dest: File,
        onProgress: (Long, Long) -> Unit,
        onStatus: (String) -> Unit,
        onMirrorFail: (Int, String) -> Unit,
    ): Result = Session(dest, onProgress, onStatus, onMirrorFail).run(preferredIndex)

    internal class Session(
        private val dest: File,
        private val onProgress: (Long, Long) -> Unit,
        private val onStatus: (String) -> Unit,
        private val onMirrorFail: (Int, String) -> Unit,
        private val connect: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
        private val nanoTime: () -> Long = System::nanoTime,
    ) {
        private val part = File(dest.path + ".part")
        private val marker = File(part.path + ".sha256")

        suspend fun run(preferredIndex: Int): Result = withContext(Dispatchers.IO) {
            onStatus("正在并行检测镜像站 HTTPS 索引延迟…")
            val probes = MIRRORS.mapIndexed { index, base ->
                async {
                    try {
                        val start = nanoTime()
                        val html = readMetadata(base)
                        val elapsed = nanoTime() - start
                        val dir = directory.findAll(html).map { it.groupValues[1] }
                            .maxByOrNull { it.replace("%3A", ":", ignoreCase = true) }
                            ?: throw IOException("未找到可用的构建目录")
                        kotlin.Result.success(Probe(index, dir, elapsed))
                    } catch (e: IOException) {
                        kotlin.Result.failure(e)
                    }
                }
            }.awaitAll().mapIndexedNotNull { index, probe ->
                probe.onFailure { onMirrorFail(index, "索引请求失败：${it.message}") }.getOrNull()
            }.sortedWith(compareBy({ it.index != preferredIndex }, { it.elapsedNs }))

            var lastError = "无法取得任何镜像站的索引，请检查网络"
            for ((index, dir, elapsed) in probes) {
                ensureActive()
                val source = "${mirrorNames[index]}（${elapsed / 1_000_000} ms）"
                val base = MIRRORS[index] + dir
                try {
                    onStatus("$source · 正在获取 SHA256SUMS…")
                    val expected = readMetadata(base + SUMS_NAME).lineSequence()
                        .mapNotNull { checksum.matchEntire(it)?.groupValues?.get(1)?.lowercase() }
                        .singleOrNull() ?: throw IOException("SHA256SUMS 中缺少或重复 $FILE_NAME 校验值")
                    onStatus("$source · 正在下载 Debian rootfs…")
                    val offset = if (marker.isFile && marker.length() == 64L && marker.readText() == expected) {
                        part.length()
                    } else 0L
                    if (!transfer(base + FILE_NAME, expected, offset)) {
                        // 过期或不合法的 Range 响应：同源只从头重试一次。
                        transfer(base + FILE_NAME, expected, 0L)
                    }
                    ensureActive()
                    onStatus("$source · 正在校验 SHA-256…")
                    if (sha256(part) != expected) {
                        part.delete()
                        marker.delete()
                        throw IOException("SHA-256 校验失败，文件已损坏")
                    }
                    ensureActive()
                    if (!part.renameTo(dest)) throw IOException("无法保存已校验的文件")
                    marker.delete()
                    onStatus("$source · SHA-256 校验通过")
                    return@withContext Result(true, dest, "${dest.length()} 字节，SHA-256 校验通过", index)
                } catch (e: IOException) {
                    lastError = "$source：${e.message}"
                    onMirrorFail(index, lastError)
                }
            }
            Result(false, null, lastError)
        }

        private inline fun <T> request(url: String, timeoutMs: Int, read: (HttpURLConnection) -> T): T {
            val conn = connect(URL(url))
            try {
                conn.connectTimeout = 5_000
                conn.readTimeout = timeoutMs
                conn.useCaches = false
                conn.setRequestProperty("User-Agent", UA)
                conn.setRequestProperty("Accept-Encoding", "identity")
                return read(conn)
            } finally {
                conn.disconnect()
            }
        }

        private fun readMetadata(url: String): String = request(url, 5_000) { conn ->
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            conn.inputStream.bufferedReader().use { input ->
                val buf = CharArray(4096)
                buildString {
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        if (length + n > 512 * 1024) throw IOException("镜像元数据过大")
                        append(buf, 0, n)
                    }
                }
            }
        }

        /** false 仅表示续传被拒，尚未写入任何字节。 */
        private suspend fun transfer(url: String, expected: String, offset: Long): Boolean = request(url, 30_000) { conn ->
            if (offset > 0) conn.setRequestProperty("Range", "bytes=$offset-")
            val start = when (val code = conn.responseCode) {
                200 -> 0L // 镜像忽略 Range：必须截断文件，且进度也从零开始。
                206 -> {
                    if (offset == 0L) throw IOException("镜像返回了未请求的分段内容")
                    val range = contentRange.matchEntire(conn.getHeaderField("Content-Range").orEmpty())
                    if (range == null || range.groupValues[1].toLongOrNull() != offset) return@request false
                    offset
                }
                416 -> if (offset > 0) return@request false else throw IOException("HTTP 416")
                else -> throw IOException("HTTP $code")
            }
            val total = conn.contentLengthLong.takeIf { it >= 0 }?.plus(start) ?: -1L
            conn.inputStream.use { input ->
                FileOutputStream(part, start > 0).use { output ->
                    // 先截断旧内容再记录哈希，避免进程中断后把旧文件当作新构建续传。
                    if (start == 0L) marker.writeText(expected)
                    val buf = ByteArray(64 * 1024)
                    var done = start
                    var lastUpdate = nanoTime()
                    onProgress(done, total)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        val now = nanoTime()
                        if (now - lastUpdate >= 100_000_000L && done != total) {
                            onProgress(done, total)
                            lastUpdate = now
                        }
                    }
                    if (total >= 0 && done != total) throw IOException("下载中断：已接收 $done / $total 字节")
                    onProgress(done, total)
                }
            }
            true
        }
    }

    /** 计算文件 SHA256（流式，不占内存）。 */
    fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(128 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
