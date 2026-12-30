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

/**
 * 负责拼装并启动 proot 命令，在 rootfs 内拉起 smbd。
 *
 * 【关键机制】（对齐 Operit 的实测实现，已在真机验证）
 * Android 禁止执行 app 私有数据目录（files/）里的文件：
 *   - Java ProcessBuilder → error=13 (EACCES)
 *   - 即便用 sh -c 也是 "Permission denied"
 * 唯一被允许执行 ELF 的位置是 nativeLibraryDir（lib/，随 APK 分发、安装时解压）。
 *
 * 因此：proot 与它的 loader 都以 lib*.so 形式放进 jniLibs，
 * 运行时直接从 nativeLibraryDir 执行；rootfs（guest 文件）仍放在 filesDir，
 * 由 proot 的 loader 机制完成 guest 二进制的执行（无需内核 execve）。
 */
class ProotLauncher(private val ctx: Context) {

    private val rootfs get() = File(ctx.filesDir, "rootfs")
    private val nativeDir: String get() = ctx.applicationInfo.nativeLibraryDir
    private val prootBin: File get() = File(nativeDir, "libproot_exec.so")
    private val loader: File get() = File(nativeDir, "libproot_loader.so")

    // Android 应用域可能不允许 link(2)。dpkg 提交 status 时必须先创建 status-old，
    // 由 PRoot 模拟硬链接；终端、维护命令和 smbd 要看到同样的文件语义。
    private fun baseArgv(workDir: String, shareDir: String) = listOf(
        prootBin.absolutePath,
        "-r", rootfs.absolutePath, "-0", "-w", workDir,
        "-b", "/dev", "-b", "/proc", "-b", "/sys",
        "-b", "/dev/urandom:/dev/random", "-b", "$shareDir:/mnt/share",
        "--link2symlink"
    )

    /**
     * 通用命令入口：在 proot rootfs 内以 bash 执行任意命令（终端 Tab / OOBE 引导安装用）。
     * 与 smbd 启动共享同一套 proot 参数与挂载，但不绑定共享目录（避免干扰 SMB 语义）。
     */
    fun buildShellArgv(command: String, workDir: String = "/root"): List<String> {
        return baseArgv(workDir, shareDirForShell()) + listOf(
            "/bin/bash", "-c",
            // 登录式 shell 语义：加载 /etc/profile，让 PATH 等与交互式一致
            "mkdir -p /mnt/share 2>/dev/null; " +
                "export HOME=/root TERM=xterm-256color; " +
                command
        )
    }

    /** 终端用的共享目录（默认 App 私有 share，不存在则临时目录）。 */
    private fun shareDirForShell(): String {
        val d = File(ctx.filesDir, "share")
        if (!d.exists()) d.mkdirs()
        return d.absolutePath
    }

    /** 交互式 shell（持续会话）：stdin/stdout 直通，供终端 Tab 使用。 */
    fun buildInteractiveShellArgv(workDir: String = "/root"): List<String> {
        return baseArgv(workDir, shareDirForShell()) + listOf(
            "/bin/bash", "--noprofile", "--rcfile", "/dev/null", "-i"
        )
    }

    internal fun startSsh(ip: String, port: Int): Process {
        val argv = baseArgv("/root", shareDirForShell()) + listOf(
            "--kill-on-exit", "/bin/bash", "-c", SshConfig.script(ip, port)
        )
        return newProcess(argv).start()
    }

    /**
     * 确保 rootfs 内有 smb.conf（新装 Samba 后 /etc/samba/ 可能为空）。
     * 这是纯文本配置，由 App 生成；不含任何 Samba 二进制。
     * 已存在则不覆盖（用户可能在终端里改过）。
     */
    fun ensureSmbConfig(): File {
        // apt normally installs a stock smb.conf without [poc]. Preserve it and
        // keep an existing DroidSMB config if the user has customized it.
        val conf = SmbIdentity(rootfs).configFile()
        if (!conf.exists()) {
            conf.parentFile?.mkdirs()
            conf.writeText(SMB_CONF)
            LogHub.i(ctx, LogHub.Module.PROOT, "SMBCONF_CREATED", conf.name)
        }
        return conf
    }

    fun buildStartSmbdArgv(shareDirHost: String, port: Int, file: File, user: String): List<String> {
        require(file.name == "smb.conf" || file.name == "droidsmb.conf")
        val config = "/etc/samba/${file.name}"
        val mounts = SmbIdentity(rootfs).mounts(user, file, File(ctx.filesDir, "smb-runtime"))
        // smbpasswd 需要先有 smb.conf（passdb 初始化）；ensureSmbConfig 已保证
        return baseArgv("/root", shareDirHost) + mounts + listOf(
            "/bin/bash", "-c",
            "mkdir -p /mnt/share /var/log/samba /var/lib/samba/private /run/samba; " +
                    (if (user == ShareAccount.DEFAULT_USER) "/usr/bin/grep -q '^pocuser:' /etc/passwd 2>/dev/null || echo 'pocuser:x:1000:1000:pocuser:/nonexistent:/usr/sbin/nologin' >> /etc/passwd; "
                    else "/usr/bin/grep -q '^$user:' /etc/passwd || exit 1; ") +
                    "/usr/bin/smbpasswd -c $config -s -a $user >/dev/null || exit 1; " +
                    "echo POC_USER_READY; " +
                    "exec /usr/sbin/smbd --foreground --no-process-group --debuglevel=1 --configfile=$config -p $port"
        )
    }

    /** proot 所需环境变量。 */
    fun buildEnv(): Map<String, String> {
        LogHub.i(ctx, LogHub.Module.PROOT, "NATIVE_BIN_CHECK",
            "proot=${prootBin.exists()}/${prootBin.length()} loader=${loader.exists()}/${loader.length()}")
        return mapOf(
            "PROOT_TMP_DIR" to File(ctx.cacheDir, "proot-tmp").apply { mkdirs() }.absolutePath,
            "PROOT_NO_SECCOMP" to "1",
            "PROOT_LOADER" to loader.absolutePath,
            "LD_LIBRARY_PATH" to nativeDir,
            "PATH" to "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
            "HOME" to "/root",
            "TERM" to "xterm-256color",
            // 覆盖 Android 注入的 TMPDIR（宿主路径在 guest 里不存在，会导致 smbd canonicalize 失败）
            "TMPDIR" to "/tmp"
        )
    }

    /**
     * 构造 ProcessBuilder。
     *
     * 【关键】用 setsid 包裹 proot，让它进入独立会话/进程组。
     * 真机实验确认：proot 退出时会向自己所在的进程组发 SIGTERM（清理其 trace 的进程树）。
     * Java ProcessBuilder 起的子进程默认继承 App 的进程组，导致 proot 一退出就把 App 一起杀掉
     * （exit-info: reason=SIGNALED status=15，表现为「停止 SMB 服务时整个 App 闪退」）。
     * setsid 后 proot 的进程组只有它自己和 smbd，退出时不会再波及 App。
     */
    fun newProcess(argv: List<String>): ProcessBuilder {
        val wrapped = listOf("/system/bin/setsid") + argv
        val pb = ProcessBuilder(wrapped)
        pb.redirectErrorStream(true)
        pb.environment().putAll(buildEnv())
        return pb
    }

    companion object {
        /** App 生成的默认 smb.conf（纯文本配置，不含 Samba 二进制）。与 v18 之前打包的版本一致。 */
        private const val SMB_CONF = """[global]
   workgroup = WORKGROUP
   server string = DroidSMB
   security = user
   map to guest = never
   log file = /var/log/samba/log.%m
   max log size = 1000
   server min protocol = SMB2
   server max protocol = SMB3
   bind interfaces only = no

[poc]
   path = /mnt/share
   browseable = yes
   read only = no
   guest ok = no
   valid users = pocuser
"""
    }
}
