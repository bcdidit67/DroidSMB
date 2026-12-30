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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.OutputStream

/**
 * proot 内交互式终端会话（用于「终端」Tab）。
 *
 * 职责：维护一个持续运行的 proot bash 会话，把用户输入送进 stdin，
 * 持续把 stdout/stderr 增量读出到 outputFlow，供 Compose 界面实时展示。
 * 退出后再次发送命令会自动重起会话。
 */
class ProotShellSession(private val ctx: Context) {

    private val launcher = ProotLauncher(ctx)
    private val rootfsDir: java.io.File get() = java.io.File(ctx.filesDir, "rootfs")

    private var proc: Process? = null
    private var stdin: OutputStream? = null
    private var readerThread: Thread? = null

    private val _output = MutableStateFlow("")
    val output: StateFlow<String> = _output

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running

    private val _cwd = MutableStateFlow("/root")
    val cwd: StateFlow<String> = _cwd

    private val outputBuf = StringBuilder()
    private val maxChars = 32_000

    fun isRootfsPresent(): Boolean =
        java.io.File(rootfsDir, "bin/bash").exists() ||
            java.io.File(rootfsDir, "usr/bin/bash").exists()

    /** 启动交互式 bash 会话（若已在运行则复用）。 */
    @Synchronized
    fun ensureStarted() {
        if (proc != null && isAlive(proc)) {
            _running.value = true
            return
        }
        if (!isRootfsPresent()) {
            appendLine("[错误] rootfs 尚未就绪，请先完成初始化")
            return
        }
        appendLine("正在启动 proot 终端...")
        val argv = launcher.buildInteractiveShellArgv(_cwd.value)
        val p = try {
            launcher.newProcess(argv).start()
        } catch (e: Exception) {
            _running.value = false
            notice("无法启动终端：${e.message}")
            LogHub.e(ctx, LogHub.Module.PROOT, "SHELL_START_FAIL", e.message.orEmpty())
            return
        }
        proc = p
        stdin = p.outputStream
        _running.value = true
        appendLine("已连接（/mnt/share 映射到应用共享目录）")

        readerThread = Thread {
            val buf = CharArray(2048)
            try {
                p.inputStream.bufferedReader().use { br ->
                    while (true) {
                        val n = br.read(buf)
                        if (n <= 0) break
                        appendText(String(buf, 0, n))
                    }
                }
            } catch (_: Exception) {
                // 进程被杀时流关闭，正常退出
            } finally {
                val code = runCatching { p.waitFor() }.getOrDefault(-1)
                appendLine("\n[进程已退出，code=$code]")
                synchronized(this) {
                    if (proc === p) {
                        proc = null
                        stdin = null
                        _running.value = false
                    }
                }
            }
        }.apply {
            isDaemon = true
            name = "proot-shell-reader"
            start()
        }
    }

    fun notice(text: String) = appendLine("[提示] $text")

    /** 仅向已启动的会话发送，不绕过网络准备或恢复已停止的会话。 */
    fun sendCommand(cmd: String) = send((cmd + "\n").toByteArray())

    /** 发送 ETX。使用管道而非 PTY 时，是否中断由前台程序决定。 */
    fun sendCtrlC() = send(byteArrayOf(3))

    private fun send(bytes: ByteArray) {
        val os = synchronized(this) { stdin } ?: return
        Thread {
            runCatching {
                synchronized(os) {
                    os.write(bytes)
                    os.flush()
                }
            }.onFailure { notice("写入失败，请重新启动终端") }
        }.start()
    }

    /** 终止当前会话。 */
    @Synchronized
    fun stop() {
        val p = proc
        proc = null
        stdin = null
        _running.value = false
        runCatching { p?.destroyForcibly() }
    }

    /** 清屏（仅清空 UI 缓冲，不影响运行中的会话）。 */
    fun clear() {
        synchronized(outputBuf) {
            outputBuf.setLength(0)
            _output.value = ""
        }
    }

    private fun appendLine(line: String) = appendText(line + "\n")

    private fun appendText(s: String) {
        synchronized(outputBuf) {
            outputBuf.append(s)
            if (outputBuf.length > maxChars) {
                outputBuf.delete(0, outputBuf.length - maxChars)
            }
            _output.value = outputBuf.toString()
        }
    }

    private fun isAlive(p: Process?): Boolean {
        if (p == null) return false
        return runCatching {
            p.exitValue()
            false
        }.getOrDefault(true)
    }
}
