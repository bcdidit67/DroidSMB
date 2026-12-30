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

import android.content.Context
import android.net.ConnectivityManager
import android.system.Os
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream

/**
 * Rootfs 管理：接收用户下载或导入的 Debian rootfs（tar.xz），解压到应用私有目录。
 *
 * 【设计前提】App 不打包任何 GNU/Linux 发行版或 Samba 二进制。
 * rootfs 由用户在 OOBE 中主动从镜像站下载（或导入本地文件），
 * Samba 由用户随后在终端中自行 apt 安装。
 *
 * 关键点：
 * - Debian rootfs 里有大量符号链接（/lib -> usr/lib 等），必须用 android.system.Os.symlink
 *   创建（java.nio 在 Android 上不可靠；外部存储 FUSE 不允许建符号链接，所以只能解压到私有目录）
 * - 解压到 rootfs.tmp 再原子 rename，中途失败不会留下半成品
 *
 * 产物目录：filesDir/rootfs/    就绪标记：filesDir/rootfs/.ready（内容为 extractorVersion）
 */
class RootfsManager(private val ctx: Context) {

    private val rootDir: File get() = File(ctx.filesDir, "rootfs")
    private val marker: File get() = File(rootDir, ".ready")
    // 解压器版本：改动解压逻辑时 +1，强制已装用户重新解压
    private val extractorVersion = 3

    /** 新版 rootfs 是否就绪（标记文件 + 版本号 + 基础可执行文件）。不要求 smbd 存在。 */
    fun isReady(): Boolean =
        marker.exists() &&
            marker.readText().trim() == extractorVersion.toString() &&
            File(rootDir, "usr/bin/bash").exists() &&
            File(rootDir, "usr/lib/aarch64-linux-gnu/ld-linux-aarch64.so.1").exists()

    /**
     * v18 及之前的打包环境可能已有 Samba，却不满足新版就绪检查。
     * 这里只能判断文件状态，不能确定来源，也不能据此自动删除数据。
     */
    fun isLegacy(): Boolean =
        !isReady() &&
            File(rootDir, "usr/sbin/smbd").exists() &&
            File(rootDir, "etc/samba/smb.conf").exists()

    /** Samba 是否已由用户安装。 */
    fun isSambaInstalled(): Boolean = RootfsSetup(rootDir).sambaInstalled()

    fun hasPendingDpkgUpdates(): Boolean = RootfsSetup(rootDir).hasPendingDpkgUpdates()

    /** 用户已确认「旧 rootfs 警告」（SharedPreferences 持久化，一次确认后不再弹首次弹窗）。 */
    fun isLegacyAcknowledged(): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_LEGACY_ACK, false)

    fun acknowledgeLegacy() {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_LEGACY_ACK, true).apply()
    }

    /** 重置：删除当前 rootfs（含旧版）与确认标记。 */
    fun reset(): Boolean {
        val ok = runCatching {
            if (rootDir.exists()) RootfsSetup.removeTree(rootDir)
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().remove(KEY_LEGACY_ACK).apply()
            true
        }.getOrElse {
            LogHub.e(ctx, LogHub.Module.PROOT, "ROOTFS_RESET_FAIL", it.message ?: "?")
            false
        }
        if (ok) LogHub.i(ctx, LogHub.Module.PROOT, "ROOTFS_RESET", "rootfs removed")
        return ok
    }

    /**
     * 安装 rootfs：从 tar.xz 文件（下载或用户导入）解压。
     * onProgress(doneBytes, message)。
     */
    suspend fun install(
        source: File,
        onProgress: (Long, String) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        val tmpDir = File(ctx.filesDir, "rootfs.tmp")
        runCatching {
            if (tmpDir.exists()) RootfsSetup.removeTree(tmpDir)
            tmpDir.mkdirs()

            LogHub.i(ctx, LogHub.Module.PROOT, "ROOTFS_EXTRACT_START", source.absolutePath)
            onProgress(0L, "开始解压")

            val total = source.length()
            var links = 0
            FileInputStream(source).use { raw ->
                links = extractTarXz(raw, tmpDir, total) { done ->
                    onProgress(done, "已解压 ${done / 1024 / 1024} MB / ${total / 1024 / 1024} MB")
                }
            }
            LogHub.i(ctx, LogHub.Module.PROOT, "ROOTFS_SYMLINKS", "created=$links")

            // 基础校验：bash 与 ld 必须存在，否则这个 tar 不是可用的 Debian rootfs
            if (!File(tmpDir, "usr/bin/bash").exists() ||
                !File(tmpDir, "usr/lib/aarch64-linux-gnu/ld-linux-aarch64.so.1").exists()
            ) {
                LogHub.e(ctx, LogHub.Module.PROOT, "ROOTFS_INVALID", "missing bash or ld loader")
                onProgress(-1L, "不是有效的 Debian arm64 rootfs")
                return@withContext false
            }

            if (rootDir.exists()) RootfsSetup.removeTree(rootDir)
            if (!tmpDir.renameTo(rootDir)) {
                LogHub.e(ctx, LogHub.Module.PROOT, "ROOTFS_RENAME_FAIL", tmpDir.absolutePath)
                onProgress(-1L, "重命名 rootfs 目录失败")
                return@withContext false
            }
            true
        }.getOrElse { e ->
            LogHub.e(ctx, LogHub.Module.PROOT, "ROOTFS_EXTRACT_FAIL", e.message ?: "unknown")
            runCatching { RootfsSetup.removeTree(tmpDir) }
            onProgress(-1L, "失败：${e.message}")
            return@withContext false
        }

        // 解压成功后再做网络配置：此时 rootDir 已就位；它自身不能让安装失败（只是便利配置）
        runCatching { prepareNetwork() }
            .onFailure { LogHub.w(ctx, LogHub.Module.PROOT, "NET_PREP_FAIL", it.message ?: "?") }
        File(rootDir, ".ready").writeText(extractorVersion.toString())
        // 旧 rootfs 已被替换，清掉确认标记
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_LEGACY_ACK).apply()
        LogHub.i(ctx, LogHub.Module.PROOT, "ROOTFS_EXTRACT_DONE", "at ${rootDir.absolutePath}")
        onProgress(-1L, "完成")
        return@withContext true
    }

    /**
     * 网络与 apt 环境：写入 resolv.conf（proot 内无 Android netd，rootfs 默认没有 DNS）、
     * policy-rc.d（阻止 apt 安装时尝试启动服务，proot 内无 systemd）、apt 源（清华镜像）。
     */
    fun prepareNetwork(): Boolean {
        val dns = currentDns() ?: "223.5.5.5"
        val ok = RootfsSetup(rootDir).prepare(dns) { step, error ->
            LogHub.w(ctx, LogHub.Module.PROOT, "NET_PREP_${step}_FAIL", error.message ?: "?")
        }
        if (ok) LogHub.i(ctx, LogHub.Module.PROOT, "ROOTFS_NET_OK", "DNS, policy-rc.d, apt")
        return ok
    }

    /** 从系统取当前网络的 DNS（ConnectivityManager），取不到返回 null。 */
    private fun currentDns(): String? = runCatching {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val lp = cm.activeNetwork?.let { cm.getLinkProperties(it) }
        lp?.dnsServers?.firstOrNull { it is java.net.Inet4Address }?.hostAddress
    }.getOrNull()

    /** 返回创建的符号链接数量。total 为压缩文件大小，用于进度估算。 */
    private fun extractTarXz(input: InputStream, destDir: File, total: Long, onBytes: (Long) -> Unit): Int {
        var links = 0
        val destCanon = destDir.canonicalPath
        val hardlinks = ArrayList<Pair<String, String>>() // linkName, targetName
        var lastReport = 0L
        // 计数流：记录从压缩文件实际读取的字节数（xz 解压流不暴露此值）
        val counted = CountingInputStream(input)

        onBytes(0L)
        XZCompressorInputStream(counted).use { xz ->
            TarArchiveInputStream(xz).use { tar ->
                var entry: TarArchiveEntry? = tar.nextEntry
                while (entry != null) {
                    val e = entry
                    val name = e.name.removePrefix("./")
                    if (name.isEmpty() || name == ".") { entry = tar.nextEntry; continue }

                    val out = File(destDir, name)
                    if (!out.canonicalPath.startsWith(destCanon)) {
                        LogHub.w(ctx, LogHub.Module.PROOT, "TAR_SKIP_TRAVERSAL", name)
                        entry = tar.nextEntry; continue
                    }

                    when {
                        e.isDirectory -> out.mkdirs()

                        e.isSymbolicLink -> {
                            out.parentFile?.mkdirs()
                            if (out.exists() || isSymlink(out)) out.delete()
                            if (symlink(e.linkName, out.absolutePath)) links++
                        }

                        e.isLink -> hardlinks.add(name to e.linkName.removePrefix("./"))

                        e.isFile -> {
                            out.parentFile?.mkdirs()
                            FileOutputStream(out).use { fos -> tar.copyTo(fos) }
                            applyMode(out, e.mode)
                            val done = counted.count.coerceAtMost(total)
                            // 每 ~4MB 报一次进度，避免回调过密
                            if (done - lastReport > 4L * 1024 * 1024) {
                                lastReport = done
                                onBytes(done)
                            }
                        }
                        else -> { /* fifo/device 跳过 */ }
                    }
                    entry = tar.nextEntry
                }
            }
        }
        onBytes(total)

        // 硬链接第二遍
        for ((linkName, target) in hardlinks) {
            val src = File(destDir, target)
            val dst = File(destDir, linkName)
            if (src.exists()) {
                dst.parentFile?.mkdirs()
                if (dst.exists()) dst.delete()
                runCatching { Os.link(src.absolutePath, dst.absolutePath) }
            }
        }
        return links
    }

    /** 用原生 Os.symlink 创建软链，失败则记录。 */
    private fun symlink(target: String, linkPath: String): Boolean {
        return runCatching {
            Os.symlink(target, linkPath)
            true
        }.getOrElse {
            LogHub.w(ctx, LogHub.Module.PROOT, "SYMLINK_FAIL", "target=$target link=$linkPath err=${it.message}")
            false
        }
    }

    private fun isSymlink(f: File): Boolean =
        runCatching { (Os.lstat(f.absolutePath).st_mode and 0xF000) == 0xA000 }.getOrDefault(false)

    private fun applyMode(f: File, mode: Int) {
        runCatching {
            if (mode and 0b001_000_000 != 0) f.setExecutable(true, false)
            if (mode and 0b000_100_000 != 0) f.setReadable(true, false)
            if (mode and 0b000_010_000 != 0) f.setWritable(true, false)
        }
    }

    fun rootPath(): String = rootDir.absolutePath

    /** 记录已读取字节数的 InputStream 包装（进度条用）。 */
    private class CountingInputStream(input: InputStream) : java.io.FilterInputStream(input) {
        var count: Long = 0L
            private set
        override fun read(): Int = super.read().also { if (it >= 0) count++ }
        override fun read(b: ByteArray, off: Int, len: Int): Int =
            super.read(b, off, len).also { if (it > 0) count += it }
    }

    companion object {
        private const val PREFS = "smb_poc_settings"
        private const val KEY_LEGACY_ACK = "legacy_rootfs_acknowledged"

    }
}
