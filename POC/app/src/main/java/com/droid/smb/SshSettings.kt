// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File

@Composable
internal fun SshSettings(vm: PocViewModel, active: Boolean) {
    val ctx = LocalContext.current.applicationContext
    val colors = MiuixTheme.colorScheme
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val status = vm.sshStatus
    val ready = !vm.legacyRootfs && !vm.oobeBusy && vm.preflight != null && vm.preflight != EngineController.Preflight.NO_ROOTFS
    val prefs = remember { ctx.getSharedPreferences("smb_poc_settings", 0) }
    var portText by remember { mutableStateOf(prefs.getInt("ssh_port", 2222).toString()) }
    var input by remember { mutableStateOf(prefs.getString("ssh_public_key", "").orEmpty()) }
    val key = SshConfig.publicKey(input)
    val port = portText.toIntOrNull() ?: 0
    var installed by remember { mutableStateOf<Boolean?>(null) }
    var ip by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var confirm by remember(active) { mutableStateOf(false) }
    var forget by remember(active) { mutableStateOf(false) }

    LaunchedEffect(active, ready, lifecycle, refresh, status.busy) {
        if (!active || !ready || status.busy) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val (address, found) = withContext(Dispatchers.IO) {
                SshConfig.lanAddress() to listOf("usr/sbin/sshd", "usr/bin/ssh-keygen").all {
                    File(ctx.filesDir, "rootfs/$it").isFile
                }
            }
            ip = address
            installed = found
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(status.summary, color = colors.onSurface, fontWeight = FontWeight.SemiBold)
            if (status.busy) {
                if (status.connection.isNotEmpty()) {
                    SettingNote("在电脑终端执行，首次连接请核对主机指纹：")
                    SelectionContainer {
                        Text("${status.connection}\n${status.fingerprint}", fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = colors.onSurface)
                    }
                }
                TextButton(text = "停止 SSH 并断开会话", enabled = status.phase != SshPhase.STOPPING,
                    onClick = vm::stopSsh, modifier = Modifier.fillMaxWidth())
            } else if (!ready) {
                SettingNote(debianStatus(vm))
                TextButton(text = "前往 Debian 环境", modifier = Modifier.fillMaxWidth(), onClick = { vm.openSettings(SettingsSection.DEBIAN) })
            } else {
                SettingNote(when (installed) {
                    null -> "正在检查 OpenSSH…"
                    false -> "请先在终端安装 OpenSSH。下方按钮只填入命令，请检查后执行，安装完成后回到这里。"
                    true -> ip?.let { "仅监听 $it · OpenSSH 已安装" } ?: "未找到局域网 IPv4，请连接可信 Wi-Fi 或以太网后刷新。"
                })
                if (installed == false) TextButton(text = "填入安装命令", onClick = { vm.openTerminal(SshConfig.INSTALL) }, modifier = Modifier.fillMaxWidth())
                TextButton(text = "刷新环境和网络", onClick = { refresh++ }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
    if (!status.busy && ready && installed == true) {
        Spacer(Modifier.height(12.dp))
        SmallTitle(text = "登录公钥与端口")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingField("端口 · 1024–65535，不能占用 4450", portText,
                    { if (it.length <= 5 && it.all(Char::isDigit)) portText = it }, KeyboardType.Number)
                SettingField("电脑的 Ed25519 公钥 · .pub 文件中的一行", input, {
                    input = if ("PRIVATE KEY" in it || it.length > 2048) "" else it.trimStart()
                }, KeyboardType.Ascii, wrap = true)
                SettingNote(when {
                    !SshConfig.validPort(port) -> "端口无效或与 SMB 冲突"
                    input.isNotBlank() && key == null -> "仅支持一行以 ssh-ed25519 开头的公钥"
                    else -> "请勿粘贴私钥。确认启动时记住公钥和端口，不保存备注，不自动启动。"
                })
                TextButton(text = "启动 SSH", enabled = ip != null && key != null && SshConfig.validPort(port),
                    colors = ButtonDefaults.textButtonColorsPrimary(), onClick = { confirm = true }, modifier = Modifier.fillMaxWidth())
                if (prefs.contains("ssh_public_key")) TextButton(text = "忘记已保存的公钥", onClick = { forget = true }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
    SettingNote("仅在可信局域网使用。登录者可控制应用内的 Debian 并访问应用有权读取的数据。SSH 与 SMB 独立启停，用完请在此停止。",
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
    ConfirmAction("允许远程操作 Debian？", "将监听 $ip:$port。持有对应私钥的人可作为 Debian root 登录，这不是 Android 系统 root。请确认公钥属于你。", "启动", show = confirm,
        onDismiss = { confirm = false }, onConfirm = {
            confirm = false
            val address = ip
            if (address != null && key != null) { input = key; vm.startSsh(ctx, address, port, key) }
        })
    ConfirmAction("忘记公钥？", "下次启动 SSH 需要重新填写公钥。", "忘记", show = forget,
        onDismiss = { forget = false }, onConfirm = {
            prefs.edit().remove("ssh_public_key").apply()
            input = ""
            forget = false
        })
}
