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
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File

/** Write smbpasswd's two prompts without closing smbd's inherited stdin. */
internal fun writeSmbPasswordAndKeepOpen(stdin: BufferedWriter, password: String) {
    stdin.write("$password\n$password\n")
    stdin.flush()
}

/**
 * POC 编排层：解压 rootfs → 启动 proot→smbd → 采集输出到日志。
 *
 * 执行方式：直接 exec nativeLibraryDir 下的 libproot_exec.so
 * （Android 只允许从 nativeLibraryDir 执行 ELF；app 数据目录会被内核/SELinux 拒绝）。
 */
class EngineController(private val ctx: Context) {

    enum class State { IDLE, EXTRACTING, STARTING, RUNNING, STOPPED, ERROR }

    data class Status(
        val state: State = State.IDLE,
        val message: String = "",
        val port: Int = 4450,
        val shareDir: String = "",
        val lastOutput: String = ""
    )

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status

    private val rootfsMgr = RootfsManager(ctx)
    /** 供 ViewModel 查询 rootfs 状态（OOBE 判定 / 旧版警告）。 */
    val rootfs: RootfsManager get() = rootfsMgr
    private val launcher = ProotLauncher(ctx)
    private var process: Process? = null

    /** 默认共享目录：POC 先用自己的私有目录，避开存储权限干扰，专注验证 smbd 链路。 */
    fun defaultShareDir(): String {
        val d = File(ctx.filesDir, "share")
        if (!d.exists()) d.mkdirs()
        // 关键：共享目录默认是 700，Samba 认证用户（uid 1000）无法访问 → 设为 777
        runCatching { android.system.Os.chmod(d.absolutePath, 511 /* 0777 */) }
            .onFailure { LogHub.w(ctx, LogHub.Module.APP, "SHARE_CHMOD_FAIL", it.message ?: "?") }
        return d.absolutePath
    }

    /** 启动前置检查结果：决定 UI 该引导用户做什么。 */
    enum class Preflight { OK, NO_ROOTFS, NO_SAMBA }

    /**
     * 启动前检查：rootfs 是否就绪、Samba 是否已由用户安装。
     * 不再自动解压/安装 —— 这些由 OOBE 引导用户完成（App 不分发 rootfs 与 Samba）。
     */
    fun preflight(): Preflight = when {
        !rootfs.isReady() -> Preflight.NO_ROOTFS
        !rootfs.isSambaInstalled() -> Preflight.NO_SAMBA
        else -> Preflight.OK
    }

    suspend fun start(shareDir: String = defaultShareDir(), port: Int = 4450) {
        // 递增 generation：让进行中的旧 stopper 放弃 pkill，避免误杀本次新起的 smbd
        synchronized(this) { generation++ }
        when (preflight()) {
            Preflight.NO_ROOTFS -> {
                _status.value = Status(State.ERROR, "rootfs not installed")
                LogHub.e(ctx, LogHub.Module.APP, "ENGINE_ABORT", "rootfs not ready (run OOBE first)")
                return
            }
            Preflight.NO_SAMBA -> {
                _status.value = Status(State.ERROR, "samba not installed")
                LogHub.e(ctx, LogHub.Module.APP, "ENGINE_ABORT", "samba not installed (install via terminal)")
                return
            }
            Preflight.OK -> Unit
        }
        _status.value = Status(State.EXTRACTING, "preparing rootfs", port, shareDir)
        LogHub.i(ctx, LogHub.Module.APP, "ENGINE_START", "port=$port share=$shareDir")

        // rootfs 已就绪：确保网络/apt 环境与 smb.conf 存在（幂等）
        val account = ShareAccount.load(ctx)
        val argv = runCatching {
            rootfs.prepareNetwork()
            launcher.buildStartSmbdArgv(shareDir, port, launcher.ensureSmbConfig(), account.user)
        }.getOrElse {
            LogHub.e(ctx, LogHub.Module.PROOT, "SMBCONF_FAIL", it.message.orEmpty())
            _status.value = Status(State.ERROR, "SMB configuration failed")
            return
        }

        // 启动 proot+smbd
        _status.value = Status(State.STARTING, "launching smbd", port, shareDir)
        LogHub.sessionStart(ctx, LogHub.Module.SMB)

        runCatching {
            // 前台服务：降低被系统（MIUI 等）冻结/回收的概率
            startFgs()
            val p = launcher.newProcess(argv).start()
            synchronized(this) { process = p }
            // Samba 4.17 在 --foreground 模式下监听 stdin；EOF 会被当作
            // “父进程已退出”而主动结束 smbd。只写入 smbpasswd 所需的两行，
            // 不要随即关闭管道，必须让它一直保持打开直到 proot 退出。
            val stdin = p.outputStream.bufferedWriter()
            try {
                writeSmbPasswordAndKeepOpen(stdin, account.password)
                _status.value = _status.value.copy(state = State.RUNNING, message = "smbd running on $port")
                LogHub.i(ctx, LogHub.Module.SMB, "SMBD_LAUNCHED", "port=$port")

                // proot/smbd 输出 → [SMB] 日志
                withContext(Dispatchers.IO) {
                    runCatching {
                        val reader: BufferedReader = p.inputStream.bufferedReader()
                        reader.useLines { lines ->
                            lines.forEach { line ->
                                LogHub.i(ctx, LogHub.Module.SMB, "OUT", line)
                                _status.value = _status.value.copy(lastOutput = line)
                            }
                        }
                    }
                }
                // 进程结束：仅在「非主动停止」时更新状态，避免与 stop() 竞争写 STOPPED
                val code = runCatching { p.waitFor() }.getOrDefault(-1)
                LogHub.w(ctx, LogHub.Module.SMB, "SMBD_EXIT", "exitCode=$code")
                if (synchronized(this) { process === p }) {
                    _status.value = _status.value.copy(state = State.STOPPED, message = "smbd exited ($code)")
                }
            } finally {
                // 只有 smbd/proot 已经结束，或启动流程异常时才发送 EOF。
                runCatching { stdin.close() }
            }
        }.onFailure { e ->
            LogHub.e(ctx, LogHub.Module.PROOT, "LAUNCH_FAIL", e.message ?: "unknown")
            _status.value = _status.value.copy(state = State.ERROR, message = "launch failed: ${e.message}")
        }
    }

    /**
     * 停止 smbd。
     *
     * 【真机采样的根因】（v16 修复，50ms 粒度采样 + exit-info 确认）
     * 旧实现只调 process.destroy()（= 对 proot 单 pid 发 SIGTERM）。实测：
     *   - 从 root 外部对 proot 发 TERM：proot 忽略（proot 对 SIGTERM 设 SIG_IGN），什么都不发生
     *   - 从 App 自己调 destroy()：proot 与全部 smbd 先消失，~200ms 后 App 进程被 SIGTERM 杀死
     *     （exit-info: reason=SIGNALED status=15，六次复现完全一致）
     * 也就是说 destroy() 在 App 内触发时，信号会沿着 proot 的 ptrace 关系扩散并最终反噬 App 自身。
     *
     * 【修复策略】不让 proot 被信号杀死，而是让它「自然退出」：
     *   1) 在 proot rootfs 内 pkill smbd（走 Samba 自己的 SIGTERM 优雅关闭流程）
     *   2) smbd 退出 → proot 的主命令（bash -c …; smbd --foreground）结束 → proot 走正常退出路径，
     *      干净地 detach 所有 tracee，不产生任何跨进程信号
     *   3) 只有在宽限期后 proot 仍未退出时，才 destroyForcibly（SIGKILL 仅针对 proot 单 pid）
     *   4) waitFor 放独立守护线程，process 字段全程 synchronized 保护，避免与 start() 竞争
     *   5) 不停前台服务：FGS 停止瞬间 MIUI 会激进清理 App 进程
     */
    fun stop() {
        LogHub.i(ctx, LogHub.Module.APP, "ENGINE_STOP")
        val myGen = synchronized(this) { ++generation }
        val p = synchronized(this) {
            val cur = process
            process = null
            cur
        }
        if (p != null) {
            // 整个停止序列放独立守护线程：主线程立即返回（不卡开关回弹动画，不 ANR）
            Thread {
                // 1) 让 smbd 自己优雅退出：在 proot 内 pkill（仅针对 smbd，不碰 proot 与 App）
                runCatching {
                    // 防竞争：用户在停止过程中又快速拨开了开关，则放弃 pkill，避免误杀新起的 smbd
                    if (synchronized(this) { generation == myGen }) {
                        val shutdown = launcher.buildShellArgv(
                            "pkill -TERM -x smbd 2>/dev/null; sleep 1; pkill -KILL -x smbd 2>/dev/null; true"
                        )
                        launcher.newProcess(shutdown).start().waitFor(5, java.util.concurrent.TimeUnit.SECONDS)
                    }
                }
                // 2) 等 proot 自然退出（smbd 退出 → proot 主命令结束 → proot 干净退出，tracee 全部 detach）
                //    宽限期后仍未退出才强杀。proot 已由 setsid 隔离进程组，退出/被杀都不会波及 App。
                runCatching {
                    if (!p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
                        LogHub.w(ctx, LogHub.Module.APP, "ENGINE_STOP_FORCE", "proot did not exit, SIGKILL")
                        p.destroyForcibly()
                        p.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)
                    }
                }
                LogHub.i(ctx, LogHub.Module.APP, "ENGINE_STOP_DONE", "proot reaped")
            }.apply { isDaemon = true; name = "proot-stopper"; start() }
        }
        // 注意：不停掉前台服务。实测 MIUI 在 FGS 停止瞬间会激进清理 App 进程。
        _status.value = Status(State.STOPPED, "stopped")
    }

    /** start/stop 竞争计数器：stop 用它判断「停止过程中用户是否又拨开了开关」。 */
    private var generation = 0

    private fun startFgs() {
        runCatching {
            val intent = Intent(ctx, SmbForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(intent)
            } else {
                ctx.startService(intent)
            }
            LogHub.i(ctx, LogHub.Module.APP, "FGS_START", "foreground service requested")
        }.onFailure { LogHub.w(ctx, LogHub.Module.APP, "FGS_FAIL", it.message ?: "unknown") }
    }

    private fun stopFgs() {
        runCatching { ctx.stopService(Intent(ctx, SmbForegroundService::class.java)) }
    }

    /** 展示日志尾部给 UI（合并 PROOT + SMB，便于解压阶段也能看到进度）。 */
    fun smbLog(): String = LogHub.tail(ctx, LogHub.Module.SMB)
    fun prootLog(): String = LogHub.tail(ctx, LogHub.Module.PROOT)
    fun appLog(): String = LogHub.tail(ctx, LogHub.Module.APP)

    fun combinedLog(): String {
        val p = LogHub.tail(ctx, LogHub.Module.PROOT, 2000)
        val s = LogHub.tail(ctx, LogHub.Module.SMB, 2000)
        return "[PROOT]\n$p\n[SMB]\n$s"
    }
}
