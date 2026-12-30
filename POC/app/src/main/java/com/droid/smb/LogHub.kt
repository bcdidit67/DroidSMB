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
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 模块化文件日志。
 *
 * 文件命名：[模块]YYYY-MM-DD.log，例如 [APP]2026-10-01.log / [PROOT]... / [SMB]...
 * 会话分隔行：每次 App 启动或服务重启时写入
 *   ================ SESSION START HH:mm:ss ================
 * 行格式：[模块][级别] yyyy-MM-dd HH:mm:ss.SSS | 事件 | 细节
 */
object LogHub {

    enum class Module(val tag: String) {
        APP("APP"),
        UI("UI"),
        PROOT("PROOT"),
        SMB("SMB")
    }

    enum class Level { DEBUG, INFO, WARN, ERROR }

    private const val SESSION_SEP = "================"
    internal const val MAX_RECORDS = 200
    private const val WINDOW_BYTES = 64 * 1024
    private val recordPattern = Regex(
        """\[([A-Z]+)]\[(DEBUG|INFO|WARN|ERROR)] (\d{4}-\d\d-\d\d \d\d:\d\d:\d\d\.\d{3}) \| ([\w.-]+)(?: \| (.*))?"""
    )

    private fun logDir(ctx: Context): File = File(ctx.filesDir, "logs")

    private fun dayStamp(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun timeStamp(): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    private fun fullStamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())

    private fun fileFor(dir: File, module: Module, day: String = dayStamp()): File =
        File(dir, "[${module.tag}]$day.log")

    private fun append(ctx: Context, module: Module, line: String) {
        runCatching {
            val dir = logDir(ctx)
            if (!dir.exists()) dir.mkdirs()
            fileFor(dir, module).appendText(line)
        }
    }

    /** 写入会话分隔行（App 启动 / 服务重启时调用）。 */
    @Synchronized
    fun sessionStart(ctx: Context, module: Module) {
        val line = "$SESSION_SEP SESSION START ${timeStamp()} $SESSION_SEP\n"
        append(ctx, module, line)
    }

    /** 旧版启动脚本含口令；在写入与读取两端都只保留事件名。 */
    private fun safeDetail(event: String, detail: String): String =
        if (event == "LAUNCH_CMD") "启动命令已隐藏" else detail.replace('\r', ' ').replace('\n', ' ')

    private fun line(module: Module, level: Level, stamp: String, event: String, detail: String) =
        "[${module.tag}][${level.name}] $stamp | $event" +
            (if (detail.isEmpty()) "" else " | ${safeDetail(event, detail)}") + "\n"

    /** 写一行日志。其他敏感信息仍由调用方保证不传入。 */
    @Synchronized
    fun log(ctx: Context, module: Module, level: Level, event: String, detail: String = "") {
        append(ctx, module, line(module, level, fullStamp(), event, detail))
    }

    fun i(ctx: Context, m: Module, event: String, detail: String = "") = log(ctx, m, Level.INFO, event, detail)
    fun w(ctx: Context, m: Module, event: String, detail: String = "") = log(ctx, m, Level.WARN, event, detail)
    fun e(ctx: Context, m: Module, event: String, detail: String = "") = log(ctx, m, Level.ERROR, event, detail)
    fun d(ctx: Context, m: Module, event: String, detail: String = "") = log(ctx, m, Level.DEBUG, event, detail)

    internal data class Record(
        val module: Module,
        val level: Level,
        val stamp: String,
        val event: String,
        val detail: String,
        val offset: Long
    ) {
        val time: String get() = stamp.substringAfter(' ')
        val isIssue: Boolean get() = level == Level.WARN || level == Level.ERROR

        fun matches(selected: Module?, query: String, issuesOnly: Boolean): Boolean =
            (selected == null || selected == module) && (!issuesOnly || isIssue) &&
                (query.isEmpty() || event.contains(query, ignoreCase = true) ||
                    detail.contains(query, ignoreCase = true) || stamp.contains(query) ||
                    level.name.contains(query, ignoreCase = true) || module.tag.contains(query, ignoreCase = true))
    }

    internal data class Snapshot(val day: String, val records: List<Record>, val unreadable: List<Module>)

    /** 仅接受完整、带本模块日志头的行。旧版脚本续行及窗口首尾残片一律不展示。 */
    private fun readRecords(file: File, module: Module): List<Record> {
        if (!file.exists()) return emptyList()
        return RandomAccessFile(file, "r").use { input ->
            val length = input.length()
            val start = (length - WINDOW_BYTES).coerceAtLeast(0L)
            input.seek(start)
            val bytes = ByteArray((length - start).toInt())
            input.readFully(bytes)
            val records = mutableListOf<Record>()
            var end = -1
            // 在字节上反向找换行，再按 UTF-8 解码；绝对字节偏移同时用作稳定列表键。
            for (i in bytes.lastIndex downTo -1) {
                if (i == -1 && start > 0) break
                if (i >= 0 && bytes[i] != '\n'.code.toByte()) continue
                val from = i + 1
                if (end > from && bytes[from] == '['.code.toByte()) {
                    val text = String(bytes, from, end - from, Charsets.UTF_8).trimEnd('\r')
                    val parts = recordPattern.matchEntire(text)?.groupValues
                    if (parts != null && parts[1] == module.tag) {
                        records += Record(module, Level.valueOf(parts[2]), parts[3], parts[4],
                            safeDetail(parts[4], parts[5]), start + from)
                        if (records.size == MAX_RECORDS) break
                    }
                }
                end = i
            }
            records
        }
    }

    internal fun reader(ctx: Context) = Reader(logDir(ctx))

    /** 由前台日志页的单个 IO 协程持有。按文件缓存，空闲时仅检查元数据。 */
    internal class Reader(private val dir: File) {
        private data class Cache(val file: File, val bytes: Long, val modified: Long, val records: List<Record>)
        private val cache = mutableMapOf<Module, Cache>()

        fun read(day: String = dayStamp()): Snapshot {
            val unreadable = mutableListOf<Module>()
            val records = Module.entries.flatMap { module ->
                val file = fileFor(dir, module, day)
                try {
                    val bytes = file.length()
                    val modified = file.lastModified()
                    val previous = cache[module]
                    if (previous != null && previous.file == file && previous.bytes == bytes && previous.modified == modified) {
                        previous.records
                    } else {
                        readRecords(file, module).also { cache[module] = Cache(file, bytes, modified, it) }
                    }
                } catch (_: IOException) {
                    unreadable += module
                    emptyList()
                } catch (_: SecurityException) {
                    unreadable += module
                    emptyList()
                }
            }
            // 文件内已按追加顺序倒排，同一毫秒的记录维持该顺序。
            return Snapshot(day, records.sortedByDescending { it.stamp }, unreadable)
        }
    }

    /** 兼容旧调用，同样限量读取并过滤旧版启动脚本。 */
    fun tail(ctx: Context, module: Module, maxChars: Int = 4000): String {
        val file = fileFor(logDir(ctx), module)
        if (!file.exists()) return "(no log)"
        return runCatching {
            readRecords(file, module).asReversed().joinToString("") {
                line(it.module, it.level, it.stamp, it.event, it.detail)
            }.takeLast(maxChars.coerceAtLeast(0))
        }.getOrDefault("")
    }
}
