// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Base64

internal object SshConfig {
    // Never let apt start the distribution's default (all-interface) sshd.
    const val INSTALL = "if /usr/sbin/policy-rc.d ssh start; then echo '检查 policy-rc.d 后再安装'; " +
        "elif [ \"\$?\" = 101 ]; then apt update && DEBIAN_FRONTEND=noninteractive apt install -y openssh-server; " +
        "else echo '检查 policy-rc.d 后再安装'; fi"

    /** Accept one ordinary Ed25519 .pub line, not private keys, options or extra principals. */
    fun publicKey(input: String): String? {
        val fields = input.trim().split(Regex("[ \\t]+"), limit = 3)
        if (fields.size < 2 || fields[0] != "ssh-ed25519" || fields[1].length != 68 ||
            input.trim().any { it == '\r' || it == '\n' || it == '\u0000' }) return null
        val blob = runCatching { Base64.getDecoder().decode(fields[1]) }.getOrNull() ?: return null
        val header = "\u0000\u0000\u0000\u000bssh-ed25519\u0000\u0000\u0000 ".toByteArray()
        if (blob.size != header.size + 32 || !blob.copyOf(header.size).contentEquals(header)) return null
        return "ssh-ed25519 ${fields[1]}"
    }

    fun validPort(port: Int) = port in 1024..65535 && port != 4450

    fun lanAddress(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { nic ->
            nic.isUp && !nic.isLoopback && listOf("wlan", "eth", "ap", "swlan").any { nic.name.startsWith(it) }
        }.flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress }?.hostAddress
    }.getOrNull()

    fun validAddress(ip: String): Boolean {
        val parts = ip.split('.')
        if (parts.size != 4 || parts.any { it.toIntOrNull() !in 0..255 || it != it.toInt().toString() }) return false
        return parts[0] == "10" || parts[0] == "172" && parts[1].toInt() in 16..31 ||
            parts[0] == "192" && parts[1] == "168"
    }

    const val HOST_KEY = "/root/.droidsmb-ssh/host_ed25519"
    const val AUTHORIZED = "/root/.droidsmb-ssh/client.pub"
    fun options(ip: String, port: Int): List<String> {
        require(validAddress(ip) && validPort(port))
        return listOf("-f", "/dev/null", "-h", HOST_KEY, "-p", "$port") + listOf(
            "ListenAddress=$ip", "PidFile=none", "AuthorizedKeysFile=$AUTHORIZED", "AllowUsers=root",
            "PermitRootLogin=prohibit-password", "AuthenticationMethods=publickey", "PubkeyAuthentication=yes",
            "PasswordAuthentication=no", "KbdInteractiveAuthentication=no", "UsePAM=no",
            "DisableForwarding=yes", "PermitUserRC=no", "MaxAuthTries=3", "LoginGraceTime=30"
        ).flatMap { listOf("-o", it) }
    }

    // stdin line 1 carries the public key, never argv or the terminal history. After that,
    // EOF (including app death) ends the supervisor. --kill-on-exit also ends existing clients.
    const val SUPERVISE = """
        server=${'$'}!
        exec 3<&0
        (read -r _ <&3 || true) &
        watcher=${'$'}!
        wait -n || true
        kill -TERM "${'$'}server" "${'$'}watcher" 2>/dev/null || true
    """

    fun script(ip: String, port: Int): String = """
        set -euo pipefail
        export LC_ALL=C
        umask 077
        IFS= read -r client
        mkdir -p /run/sshd /root/.droidsmb-ssh
        chmod 700 /root/.droidsmb-ssh
        printf '%s\n' "${'$'}client" > $AUTHORIZED
        trap 'rm -f -- $AUTHORIZED' EXIT
        /usr/bin/ssh-keygen -l -f $AUTHORIZED >/dev/null
        if [ ! -s $HOST_KEY ]; then
            /usr/bin/ssh-keygen -q -t ed25519 -N '' -f $HOST_KEY </dev/null
        fi
        fingerprint=${'$'}(/usr/bin/ssh-keygen -y -f $HOST_KEY </dev/null | /usr/bin/ssh-keygen -lf - | cut -d ' ' -f 2)
        [[ ${'$'}fingerprint == SHA256:* ]]
        echo "DROIDSMB_HOST ${'$'}fingerprint"
        /usr/sbin/sshd -D -e ${options(ip, port).joinToString(" ")} </dev/null &
        $SUPERVISE
    """.trimIndent()
}

internal enum class SshPhase { OFF, STARTING, LISTENING, STOPPING }

internal data class SshStatus(
    val phase: SshPhase = SshPhase.OFF,
    val summary: String = "已关闭 · 仅允许公钥登录",
    val connection: String = "",
    val fingerprint: String = ""
) {
    val busy get() = phase != SshPhase.OFF
}

/** One explicit, non-persistent session owned by the ViewModel, not the interactive shell. */
internal class SshServer {
    var status by mutableStateOf(SshStatus())
        private set
    private var process: Process? = null
    private var stopReason: String? = null

    @Synchronized
    fun start(scope: CoroutineScope, ip: String, port: Int, publicKey: String, spawn: () -> Process) {
        if (status.busy) return
        val key = requireNotNull(SshConfig.publicKey(publicKey))
        require(SshConfig.validAddress(ip) && SshConfig.validPort(port))
        stopReason = null
        status = SshStatus(SshPhase.STARTING, "正在启动…")
        scope.launch(Dispatchers.IO) {
            val timeout = launch {
                delay(20_000)
                synchronized(this@SshServer) {
                    if (status.phase == SshPhase.STARTING) stop("SSH 启动超时，请检查 OpenSSH 和网络")
                }
            }
            var failure = "SSH 启动失败，请检查 OpenSSH 安装和网络"
            var fingerprint = ""
            var child: Process? = null
            try {
                val p = spawn()
                child = p
                synchronized(this@SshServer) {
                    process = p
                    if (stopReason != null) p.outputStream.close() else {
                        p.outputStream.write("$key\n".toByteArray())
                        p.outputStream.flush()
                    }
                }
                // Do not forward daemon output, peer addresses or keys to LogHub.
                p.inputStream.bufferedReader().useLines { lines ->
                    for (line in lines) when {
                        line.startsWith("DROIDSMB_HOST SHA256:") -> fingerprint = line.substringAfter(' ')
                        line.startsWith("Server listening on $ip port $port.") -> synchronized(this@SshServer) {
                            if (status.phase == SshPhase.STARTING) {
                                status = SshStatus(SshPhase.LISTENING, "监听中 · 端口 $port", "ssh -p $port root@$ip", fingerprint)
                                failure = "SSH 服务已退出"
                            }
                        }
                        "Address already in use" in line -> failure = "端口已占用，请更换端口"
                        "Cannot assign requested address" in line -> failure = "局域网地址已变更，请刷新"
                    }
                }
            } catch (_: Exception) {
                failure = "无法运行 SSH 服务，请检查 Debian 环境"
            } finally {
                timeout.cancel()
                runCatching { child?.outputStream?.close() }
                child?.waitFor()
                synchronized(this@SshServer) {
                    process = null
                    status = SshStatus(summary = stopReason ?: failure)
                }
            }
        }
    }

    @Synchronized
    fun stop(reason: String = "已关闭 · 仅允许公钥登录") {
        if (!status.busy || status.phase == SshPhase.STOPPING) return
        stopReason = reason
        status = SshStatus(SshPhase.STOPPING, "正在停止…")
        runCatching { process?.outputStream?.close() }
    }
}
