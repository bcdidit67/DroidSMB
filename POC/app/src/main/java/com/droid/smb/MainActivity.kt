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

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.HighlightOff
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Cottage
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Subject
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Wifi
import top.yukonga.miuix.kmp.basic.TabRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LogHub.sessionStart(this, LogHub.Module.APP)
        LogHub.i(this, LogHub.Module.APP, "APP_START", "DroidSMB launched (miuix bottombar)")

        AppThemeState.load(this)
        setContent {
            MiuixApp {
                PocApp()
            }
        }
    }
}

// ---------------- ViewModel ----------------

class PocViewModel : ViewModel() {
    private var engine: EngineController? = null

    var shareDir by mutableStateOf("")
        private set
    var shareDirDisplay by mutableStateOf("")
        private set
    var port by mutableStateOf("4450")
        private set
    var state by mutableStateOf("IDLE")
        private set
    var mirrorIndex by mutableIntStateOf(-1)
        private set
    var autoRedirect by mutableStateOf(false)
        private set
    var followOutput by mutableStateOf(true)
        private set
    internal var commands by mutableStateOf(TerminalCommand.defaults)
        private set
    internal var settingsSection by mutableStateOf(SettingsSection.INDEX)
        private set
    internal fun openSettings(section: SettingsSection) {
        settingsSection = section
        requestTab(4)
    }
    internal fun showSettingsIndex() { settingsSection = SettingsSection.INDEX }

    internal fun saveCommands(ctx: android.content.Context, items: List<TerminalCommand>) {
        prefs(ctx).edit().putString("terminal_commands", TerminalCommand.encode(items)).apply()
        commands = items.toList()
    }

    var terminalInput by mutableStateOf("")
    var preparingShell by mutableStateOf(false)
        private set
    internal var savingAccount by mutableStateOf(false)
        private set
    val serviceBusy get() = state in setOf("RUNNING", "EXTRACTING", "STARTING")

    internal fun saveAccount(ctx: android.content.Context, user: String, password: String?, done: (String?) -> Unit) {
        if (serviceBusy || savingAccount || oobeBusy) return
        val app = ctx.applicationContext
        savingAccount = true
        viewModelScope.launch {
            try {
                val error = withContext(Dispatchers.IO) {
                    try {
                        if (user != ShareAccount.username(app)) SmbIdentity(File(app.filesDir, "rootfs")).checkChange(user)
                        ShareAccount.save(app, user, password)
                        null
                    } catch (e: IllegalArgumentException) {
                        e.message ?: "账户格式错误"
                    } catch (_: Exception) {
                        "无法检查或保存账户，请检查 Debian 环境"
                    }
                }
                done(error)
            } finally {
                savingAccount = false
            }
        }
    }
    private fun prefs(ctx: android.content.Context) = ctx.getSharedPreferences("smb_poc_settings", 0)
    fun changeMirror(ctx: android.content.Context, index: Int) {
        mirrorIndex = index
        prefs(ctx).edit().putInt("rootfs_mirror", index).apply()
    }
    fun changeAutoRedirect(ctx: android.content.Context, enabled: Boolean) {
        autoRedirect = enabled
        prefs(ctx).edit().putBoolean("auto_redirect", enabled).apply()
        if (enabled) refreshRootStates(ctx)
    }
    fun changeFollowOutput(ctx: android.content.Context, enabled: Boolean) {
        followOutput = enabled
        prefs(ctx).edit().putBoolean("follow_output", enabled).apply()
    }
    /** proot 终端会话（终端 Tab 用；惰性创建，随 ViewModel 生命周期存活） */
    private var shellInst: ProotShellSession? = null
    fun shell(ctx: android.content.Context): ProotShellSession =
        shellInst ?: ProotShellSession(ctx.applicationContext).also { shellInst = it }

    private val ssh = SshServer()
    internal val sshStatus get() = ssh.status
    internal fun stopSsh() = ssh.stop()
    internal fun startSsh(ctx: android.content.Context, ip: String, port: Int, key: String) {
        val app = ctx.applicationContext
        if (sshStatus.busy || legacyRootfs || oobeBusy || preflight == null || preflight == EngineController.Preflight.NO_ROOTFS) return
        val normalized = SshConfig.publicKey(key) ?: return
        if (!SshConfig.validPort(port) || !SshConfig.validAddress(ip)) return
        prefs(app).edit().putString("ssh_public_key", normalized).putInt("ssh_port", port).apply()
        ssh.start(viewModelScope, ip, port, normalized) {
            check(SshConfig.lanAddress() == ip && RootfsManager(app).isReady())
            ProotLauncher(app).startSsh(ip, port)
        }
    }
    /** 445→4450 重定向状态：null=未知，true=已挂，false=未挂 */
    var redirectOn by mutableStateOf<Boolean?>(null)
        private set

    fun bind(ctx: android.content.Context): EngineController {
        return engine ?: EngineController(ctx.applicationContext).also { controller ->
            engine = controller
            viewModelScope.launch { controller.status.collect { state = it.state.name } }
        }
    }

    fun refreshDefault(ctx: android.content.Context) {
        if (shareDir.isEmpty()) {
            shareDir = bind(ctx).defaultShareDir()
            shareDirDisplay = shareDir
            val p = prefs(ctx)
            mirrorIndex = p.getInt("rootfs_mirror", -1).takeIf { it in RootfsDownloader.mirrorNames.indices } ?: -1
            autoRedirect = p.getBoolean("auto_redirect", false)
            followOutput = p.getBoolean("follow_output", true)
            commands = TerminalCommand.decode(p.getString("terminal_commands", null))
        }
    }

    override fun onCleared() {
        ssh.stop()
        shellInst?.stop()
    }

    fun setShareDirFromTreeUri(ctx: android.content.Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val resolved = ShareDirResolver.resolveTreeUri(uri)
            withContext(Dispatchers.Main) {
                if (resolved != null) {
                    shareDir = resolved
                    shareDirDisplay = resolved
                    LogHub.i(ctx, LogHub.Module.UI, "SHARE_DIR_SAF", resolved)
                } else {
                    shareDirDisplay = uri.toString()
                    LogHub.w(ctx, LogHub.Module.UI, "SHARE_DIR_SAF_UNRESOLVED", uri.toString())
                }
            }
        }
    }

    fun setShareDirPath(path: String, ctx: android.content.Context) {
        shareDir = path
        shareDirDisplay = path
        LogHub.i(ctx, LogHub.Module.UI, "SHARE_DIR_SET", path)
    }

    fun updateShareDirDisplay(text: String) {
        shareDirDisplay = text
    }

    fun start(ctx: android.content.Context) = viewModelScope.launch {
        if (serviceBusy || oobeBusy || savingAccount) return@launch
        // 启动前置检查：rootfs 未就绪 / Samba 未装 / 旧 rootfs 未重置 → 弹拦截，不启动
        val e = bind(ctx)
        val pf = withContext(Dispatchers.IO) { e.preflight() }
        preflight = pf
        if (legacyRootfs || pf != EngineController.Preflight.OK) {
            startBlocked = true
            LogHub.w(ctx, LogHub.Module.UI, "START_BLOCKED", "legacy=$legacyRootfs preflight=$pf")
            return@launch
        }
        if (serviceBusy || oobeBusy || savingAccount) return@launch
        state = "STARTING"
        viewModelScope.launch(Dispatchers.IO) { e.start(shareDir = shareDir, port = port.toIntOrNull() ?: 4450) }
        // 开关联动：启动服务时自动挂 445→4450 重定向（无 root 时静默失败，服务本身不受影响）
        if (autoRedirect) viewModelScope.launch(Dispatchers.IO) {
            val r = RootNetRules.addRules()
            redirectOn = RootNetRules.isPresent()
            if (r.ok) LogHub.i(ctx, LogHub.Module.UI, "REDIRECT_ADD", "auto on start")
            else LogHub.w(ctx, LogHub.Module.UI, "REDIRECT_ADD_FAIL", r.detail)
        }
    }

    fun stop(ctx: android.content.Context) {
        bind(ctx).stop()
        state = "STOPPED"
        // 开关联动：停止服务时自动摘除重定向规则
        if (autoRedirect || redirectOn == true) viewModelScope.launch(Dispatchers.IO) {
            val r = RootNetRules.removeRules()
            redirectOn = RootNetRules.isPresent()
            if (r.ok) LogHub.i(ctx, LogHub.Module.UI, "REDIRECT_DEL", "auto on stop")
            else LogHub.w(ctx, LogHub.Module.UI, "REDIRECT_DEL_FAIL", r.detail)
        }
    }

    /** 手动开关重定向规则（单开关按钮）：want=true 插入，false 移除；移除返回实际条数。 */
    fun setRedirect(ctx: android.content.Context, want: Boolean, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) {
                if (want) RootNetRules.addRules() else RootNetRules.removeRules()
            }
            redirectOn = withContext(Dispatchers.IO) { RootNetRules.isPresent() }
            val msg = when {
                !r.ok -> "操作失败：${r.detail}"
                want -> "已插入重定向规则"
                r.count > 0 -> "已移除 ${r.count} 条规则（Windows 需断开重连才生效）"
                else -> "规则本就不存在，无需移除"
            }
            LogHub.i(
                ctx, LogHub.Module.UI,
                if (want) "REDIRECT_MANUAL_ADD" else "REDIRECT_MANUAL_DEL",
                "ok=${r.ok} count=${r.count} ${r.detail.take(120)}"
            )
            onResult(msg)
        }
    }

    /** 查询规则状态（进主页时刷新）。 */
    fun refreshRootStates(ctx: android.content.Context) {
        viewModelScope.launch {
            redirectOn = withContext(Dispatchers.IO) { RootNetRules.isPresent() }
        }
    }

    // ---------------- OOBE / rootfs 状态 ----------------

    /** OOBE 步骤。IDLE=已完成或不需要；其余为进行中的步骤。 */
    enum class Oobe { IDLE, DOWNLOAD, IMPORT, EXTRACT, INSTALL_SAMBA, DONE }

    var oobe by mutableStateOf(Oobe.IDLE)
        private set
    var oobeBusy by mutableStateOf(false)
        private set
    /** 下载进度：done bytes / total bytes（total 未知时 -1）。 */
    var oobeDownloadDone by mutableStateOf(0L)
        private set
    var oobeDownloadTotal by mutableStateOf(-1L)
        private set
    /** 解压进度：done / total（压缩字节）。 */
    var oobeExtractDone by mutableStateOf(0L)
        private set
    var oobeExtractTotal by mutableStateOf(-1L)
        private set
    var oobeMessage by mutableStateOf("")
        private set
    var oobeError by mutableStateOf("")
        private set
    /** 启动前置检查：null=未检查，否则为检查结果。 */
    var preflight by mutableStateOf<EngineController.Preflight?>(null)
        private set
    /** 旧版打包 rootfs 是否仍在设备上（需要警告）。 */
    var legacyRootfs by mutableStateOf(false)
        private set
    /** 旧 rootfs 首次警告弹窗是否已确认过。 */
    var legacyAcknowledged by mutableStateOf(true)
        private set

    /** 启动时刷新 rootfs 状态（OOBE 判定 / 旧版警告 / preflight）。 */
    suspend fun refreshRootfsState(ctx: android.content.Context) {
        val e = bind(ctx)
        val snapshot = withContext(Dispatchers.IO) {
            val pf = e.preflight()
            RootfsSnapshot(e.rootfs.isLegacy(), e.rootfs.isLegacyAcknowledged(), pf,
                pf == EngineController.Preflight.NO_SAMBA && e.rootfs.hasPendingDpkgUpdates())
        }
        applyRootfsState(snapshot.legacy, snapshot.ack, snapshot.pf, snapshot.pending)
    }

    private data class RootfsSnapshot(
        val legacy: Boolean, val ack: Boolean, val pf: EngineController.Preflight, val pending: Boolean
    )

    var dpkgPending by mutableStateOf(false)
        private set
    val sambaInstallCommand get() = if (dpkgPending) OOBE_RECOVER_CMD else OOBE_INSTALL_CMD

    internal fun applyRootfsState(legacy: Boolean, ack: Boolean, pf: EngineController.Preflight, pending: Boolean = false) {
        if (oobeBusy) return
        legacyRootfs = legacy
        legacyAcknowledged = ack
        dpkgPending = pending && pf == EngineController.Preflight.NO_SAMBA
        if (preflight == EngineController.Preflight.NO_SAMBA && pf == EngineController.Preflight.OK) {
            if (oobe == Oobe.INSTALL_SAMBA || awaitingSamba) {
                oobe = Oobe.DONE
                oobeError = ""
            }
            awaitingSamba = false
            if (terminalPrefill == OOBE_INSTALL_CMD || terminalPrefill == OOBE_RECOVER_CMD) terminalPrefill = null
            if (terminalInput == OOBE_INSTALL_CMD || terminalInput == OOBE_RECOVER_CMD) terminalInput = ""
        }
        preflight = pf
    }

    private var awaitingSamba = false

    /** 旧 rootfs 警告弹窗：用户点确定后调用。 */
    fun acknowledgeLegacy(ctx: android.content.Context) {
        bind(ctx).rootfs.acknowledgeLegacy()
        legacyAcknowledged = true
    }

    /** 重置 rootfs（删除旧版，进入 OOBE 重新开始）。 */
    fun resetRootfs(ctx: android.content.Context) {
        if (serviceBusy || sshStatus.busy || savingAccount || oobeBusy || preparingShell || shellInst?.running?.value == true) return
        oobeBusy = true
        awaitingSamba = false
        dpkgPending = false
        terminalInput = ""
        terminalPrefill = null
        shellInst?.clear()
        viewModelScope.launch(Dispatchers.IO) {
            val ok = bind(ctx).rootfs.reset()
            withContext(Dispatchers.Main) {
                oobeBusy = false
                if (ok) {
                    legacyRootfs = false
                    preflight = EngineController.Preflight.NO_ROOTFS
                    oobeError = ""
                    startOobe()
                } else {
                    oobeError = "重置失败，请查看日志"
                }
            }
        }
    }

    /** 开始 OOBE（从主页/设置页入口）。 */
    fun startOobe() {
        // A ready rootfs must never be downloaded again just because the user
        // wants to continue the Samba setup. The reset action is explicit.
        if (oobeBusy || legacyRootfs) return
        val next = when (preflight) {
            EngineController.Preflight.NO_ROOTFS -> Oobe.DOWNLOAD
            EngineController.Preflight.NO_SAMBA -> Oobe.INSTALL_SAMBA
            EngineController.Preflight.OK -> Oobe.DONE
            null -> return
        }
        oobe = next
        oobeBusy = false
        oobeError = ""
        oobeMessage = ""
        oobeDownloadDone = 0L
        oobeDownloadTotal = -1L
        oobeExtractDone = 0L
        oobeExtractTotal = -1L
    }

    fun closeOobe() {
        if (oobeBusy) return
        oobe = Oobe.IDLE
    }

    fun openSambaTerminal() {
        awaitingSamba = true
        openTerminal(sambaInstallCommand)
        closeOobe()
    }

    // v21 可能已写入 .ready 却尚未配好 DNS，不能等启动 smbd 时才修复。
    fun prepareShell(ctx: android.content.Context) {
        if (preparingShell || oobeBusy || legacyRootfs) return
        val session = shell(ctx)
        val rootfs = bind(ctx).rootfs
        preparingShell = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (rootfs.isReady()) {
                        if (!rootfs.prepareNetwork()) session.notice("部分网络配置失败，请查看 PROOT 日志")
                        session.ensureStarted()
                    }
                }
            } finally {
                preparingShell = false
            }
        }
    }

    /** 第 1 步：下载 rootfs（多镜像自动回退）→ 校验 → 解压。 */
    fun oobeDownload(ctx: android.content.Context) {
        if (oobeBusy || oobe != Oobe.DOWNLOAD || preflight != EngineController.Preflight.NO_ROOTFS) return
        oobeBusy = true
        oobeError = ""
        oobeDownloadDone = 0L
        oobeDownloadTotal = -1L
        oobeMessage = "正在获取镜像信息…"
        viewModelScope.launch(Dispatchers.IO) {
            val dest = java.io.File(ctx.cacheDir, "rootfs.tar.xz")
            val r = RootfsDownloader.download(mirrorIndex, dest, { done, total ->
                oobeDownloadDone = done
                oobeDownloadTotal = total
            }, { status ->
                oobeMessage = status
            }) { idx, detail ->
                LogHub.w(ctx, LogHub.Module.PROOT, "OOBE_MIRROR_FAIL", "#$idx $detail")
            }
            if (!r.ok) {
                LogHub.e(ctx, LogHub.Module.PROOT, "OOBE_DOWNLOAD_FAIL", r.detail)
                withContext(Dispatchers.Main) {
                    oobeError = "下载失败：${r.detail}\n请检查网络后重试，或导入本地文件。"
                    oobeBusy = false; oobeMessage = ""
                }
                return@launch
            }
            LogHub.i(ctx, LogHub.Module.PROOT, "OOBE_DOWNLOAD_OK", "#${r.mirrorIndex} ${dest.length()} bytes; verified")
            withContext(Dispatchers.Main) { oobe = Oobe.EXTRACT; oobeMessage = "正在解压…" }
            installRootfs(ctx, dest)
        }
    }

    /** 第 1 步（导入）：用户选择本地 tar.xz → 解压。 */
    fun oobeImport(ctx: android.content.Context, uri: Uri) {
        if (oobeBusy || oobe != Oobe.DOWNLOAD || preflight != EngineController.Preflight.NO_ROOTFS) return
        oobeBusy = true
        oobeError = ""
        oobeMessage = "正在读取文件…"
        viewModelScope.launch(Dispatchers.IO) {
            // content:// 可能不可直接按文件读，先复制到 cache
            val dest = java.io.File(ctx.cacheDir, "rootfs-import.tar.xz")
            val copied = runCatching {
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    java.io.FileOutputStream(dest).use { out -> input.copyTo(out) }
                } != null
            }.getOrDefault(false)
            if (!copied) {
                withContext(Dispatchers.Main) { oobeError = "无法读取所选文件"; oobeBusy = false; oobeMessage = "" }
                return@launch
            }
            withContext(Dispatchers.Main) { oobe = Oobe.EXTRACT; oobeMessage = "正在解压…" }
            installRootfs(ctx, dest)
        }
    }

    /** 第 2 步：解压并安装 rootfs，完成后进入第 3 步。 */
    private suspend fun installRootfs(ctx: android.content.Context, source: java.io.File) {
        oobeExtractTotal = source.length()
        oobeExtractDone = 0L
        val ok = bind(ctx).rootfs.install(source) { done, msg ->
            oobeExtractDone = done
            if (msg.isNotEmpty()) oobeMessage = msg
        }
        if (ok) source.delete() // 仅删除本应用的缓存副本，不触碰用户选择的原件
        withContext(Dispatchers.Main) {
            oobeBusy = false
            if (ok) {
                preflight = EngineController.Preflight.NO_SAMBA
                legacyRootfs = false
                oobe = Oobe.INSTALL_SAMBA
                oobeMessage = ""
            } else {
                oobeError = oobeMessage.ifBlank { "解压失败" }
                oobeMessage = ""
                oobe = Oobe.DOWNLOAD
            }
        }
    }

    fun finishOobe() {
        requestTab(0)
        oobe = Oobe.IDLE
    }

    /** 跳转到终端 Tab 并预填命令（OOBE 第 3 步用）。 */
    var terminalPrefill by mutableStateOf<String?>(null)
        private set
    internal fun openTerminal(cmd: String) {
        if (cmd.isBlank() || !isSingleCommand(cmd)) return
        terminalPrefill = cmd
        requestTab(2)
    }
    fun cancelTerminalPrefill() { terminalPrefill = null }
    fun consumeTerminalPrefill(active: Boolean, replaceDraft: Boolean = false) {
        if (!active) return
        val line = terminalPrefill ?: return
        if (!replaceDraft && terminalInput.isNotEmpty() && terminalInput != line) return
        terminalInput = line
        terminalPrefill = null
    }

    /** 启动被拦截时显示弹窗（由 StartBlockedDialog 读取后置 false）。 */
    var startBlocked by mutableStateOf(false)
    /** 需要跳转到的 Tab 索引（-1=无）；PocApp 观察它执行翻页。 */
    var pendingTab by mutableStateOf(-1)
    fun requestTab(index: Int) {
        if (index != 4) showSettingsIndex()
        pendingTab = index
    }
    fun consumePendingTab(): Int = pendingTab.also { pendingTab = -1 }
}

// ---------------- SAF treeUri → 真实路径 ----------------

object ShareDirResolver {
    fun resolveTreeUri(uri: Uri): String? {
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(uri) ?: return null
            val split = docId.split(':', limit = 2)
            if (split.size != 2) return null
            val volume = split[0]
            val rel = split[1]
            if (volume != "primary") return null
            val base = android.os.Environment.getExternalStorageDirectory().absolutePath
            if (rel.isBlank()) base else File(base, rel).absolutePath
        }.getOrNull()
    }
}

/** 枚举网卡取局域网 IPv4（优先 wlan，其次 eth/ap；忽略 loopback 与未启用网卡）。 */
private fun resolveLanIp(): String? {
    return runCatching {
        val wlan = mutableListOf<String>()
        val other = mutableListOf<String>()
        val en = java.net.NetworkInterface.getNetworkInterfaces()
        while (en.hasMoreElements()) {
            val nif = en.nextElement()
            if (!nif.isUp || nif.isLoopback) continue
            val addrs = nif.inetAddresses.toList()
                .filterIsInstance<java.net.Inet4Address>()
                .filter { !it.isLoopbackAddress }
                .mapNotNull { it.hostAddress }
            if (addrs.isNotEmpty()) {
                if (nif.name.startsWith("wlan")) wlan += addrs else other += addrs
            }
        }
        (wlan + other).firstOrNull()
    }.getOrNull()
}

// ---------------- 底栏目的地（KSU BottomBarDestination 同款）----------------

private enum class BottomBarDestination(val label: String, val icon: ImageVector) {
    Home("主页", Icons.Rounded.Cottage),
    Share("共享", Icons.Rounded.Folder),
    Terminal("终端", Icons.Rounded.Terminal),
    Log("日志", Icons.Rounded.Subject),
    Settings("设置", Icons.Rounded.Settings)
}

// ---------------- UI ----------------

@Composable
fun PocApp(vm: PocViewModel = viewModel()) {
    val ctx = LocalContext.current
    val colorScheme = MiuixTheme.colorScheme
    val scrollBehavior = MiuixScrollBehavior()
    val wide = LocalConfiguration.current.screenWidthDp >= 720
    var tabIndex by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    var autoOobeDone by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // 唯一的前台检测循环。进入终端后即使用户切走，安装完成也能更新主页。
    LaunchedEffect(lifecycle, vm.oobe, vm.oobeBusy, tabIndex) {
        vm.refreshDefault(ctx)
        if (vm.oobeBusy) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            do {
                vm.refreshRootfsState(ctx)
                if (vm.preflight != EngineController.Preflight.NO_SAMBA) break
                if (vm.oobe != PocViewModel.Oobe.INSTALL_SAMBA && tabIndex != 2 && !vm.shell(ctx).running.value) break
                delay(2000)
            } while (true)
        }
    }

    // 导入 rootfs 用（OOBE 第 1 步「导入」）
    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) vm.oobeImport(ctx, uri)
    }

    // OOBE 进行中：全屏引导页
    if (vm.oobe != PocViewModel.Oobe.IDLE) {
        OobeScreen(vm, ctx, importPicker)
        return
    }

    // 首次启动且 rootfs 未就绪：自动进入 OOBE（仅一次；之后用户可从设置页/拦截弹窗手动进入）
    LaunchedEffect(vm.preflight) {
        val pf = vm.preflight ?: return@LaunchedEffect
        if (!autoOobeDone && pf == EngineController.Preflight.NO_ROOTFS && !vm.legacyRootfs) {
            autoOobeDone = true
            vm.startOobe()
        }
    }

    // 旧 rootfs 首次警告弹窗（3 秒后才能点确定）
    if (vm.legacyRootfs && !vm.legacyAcknowledged) {
        LegacyRootfsDialog(vm, ctx)
    }

    // 启动拦截弹窗：rootfs 未就绪 / Samba 未装 / 旧 rootfs 未重置
    if (vm.startBlocked) {
        StartBlockedDialog(vm, ctx) { vm.startBlocked = false }
    }

    val safPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            vm.setShareDirFromTreeUri(ctx, uri)
        }
    }

    val fmLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val path = result.data?.getStringExtra(FilePickerActivity.EXTRA_RESULT_PATH)
        if (!path.isNullOrBlank()) vm.setShareDirPath(path, ctx)
    }

    val destinations = BottomBarDestination.entries
    val items = destinations.map { NavigationItem(label = it.label, icon = it.icon) }

    // 页面切换动画：HorizontalPager（左右滑动切换 + 滑动跟手过渡）
    val pagerState = rememberPagerState(initialPage = vm.pendingTab.takeIf { it >= 0 } ?: tabIndex) { destinations.size }
    val pagerScope = androidx.compose.runtime.rememberCoroutineScope()
    // 点底栏：点击回调直接协程起翻页动画（不经 LaunchedEffect 等一帧重组，切换更跟手）
    fun switchTab(index: Int, requested: Boolean = false) {
        if (!requested) vm.showSettingsIndex()
        tabIndex = index
        if (index != pagerState.targetPage) {
            pagerScope.launch { pagerState.animateScrollToPage(index) }
        }
    }
    // 滑动翻页 → 底栏选中态跟随
    LaunchedEffect(pagerState.currentPage) {
        if (tabIndex != pagerState.currentPage) tabIndex = pagerState.currentPage
    }
    // ViewModel 请求跳转 Tab（OOBE 第 3 步「打开终端」等）
    LaunchedEffect(vm.pendingTab) {
        val t = vm.pendingTab
        if (t >= 0) {
            vm.consumePendingTab()
            switchTab(t, requested = true)
        }
    }

    // 取景层：液态玻璃/模糊共用（内容侧必须挂 layerBackdrop 才能采到画面）
    val blurBackdrop = rememberBlurBackdrop(true)

    Scaffold(
        topBar = {
            // 二级页复用可折叠顶栏；只切换标题和返回键，不再在页面内堆第二排标题。
            val section = if (pagerState.currentPage == BottomBarDestination.Settings.ordinal)
                vm.settingsSection else SettingsSection.INDEX
            val blur = AppThemeState.enableBlur && blurBackdrop != null
            BlurredBar(blurBackdrop, blurActive = blur) {
                SettingsTransition(section, Modifier.background(if (blur) Color.Transparent else colorScheme.surface)) { page ->
                    TopAppBar(
                        title = if (page == SettingsSection.INDEX) "DroidSMB" else page.title,
                        navigationIcon = {
                            if (page != SettingsSection.INDEX) {
                                IconButton(onClick = vm::showSettingsIndex) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回设置",
                                        tint = colorScheme.onSurface)
                                }
                            }
                        },
                        scrollBehavior = scrollBehavior,
                        color = Color.Transparent,
                    )
                }
            }
        },
        bottomBar = {
            if (wide) {
                Spacer(Modifier.navigationBarsPadding())
            } else if (AppThemeState.floatingBottomBar) {
                if (blurBackdrop != null) {
                    // 液态玻璃悬浮底栏：全宽 Box + BottomCenter 居中（IntrinsicSize.Min 自适应宽必须显式居中）
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        val bottomInset = WindowInsets.navigationBars
                            .asPaddingValues().calculateBottomPadding()
                        val bottomPad = if (bottomInset != 0.dp) 8.dp + bottomInset else 28.dp
                        FloatingBottomBar(
                            modifier = Modifier
                                .padding(start = 28.dp, end = 28.dp, bottom = bottomPad),
                            selectedIndex = tabIndex,
                            onSelected = { switchTab(it) },
                            backdrop = blurBackdrop,
                            tabsCount = items.size,
                            // 「液态玻璃」开关只管底栏效果；关闭时走实色胶囊回退
                            isBlurEnabled = AppThemeState.glassEffect,
                        ) { activateTab ->
                            items.forEachIndexed { index, item ->
                                FloatingBottomBarItem(
                                    selected = tabIndex == index,
                                    onClick = { activateTab(index) },
                                    modifier = Modifier.defaultMinSize(minWidth = 76.dp)
                                ) {
                                    Icon(imageVector = item.icon, contentDescription = item.label)
                                    Text(
                                        text = item.label,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                } else {
                    MiuixBottomBar(items, tabIndex) { switchTab(it) }
                }
            } else {
                MiuixBottomBar(items, tabIndex) { switchTab(it) }
            }
        }
    ) { paddings ->
        // 内容 edge-to-edge 全屏铺开（延伸到顶栏/底栏下方），取景层才能采到玻璃/模糊背后的真实画面
        // —— KSU 同款：bars 高度作为 LazyColumn 的 contentPadding
        Row(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .then(if (blurBackdrop != null) Modifier.layerBackdrop(blurBackdrop) else Modifier)
        ) {
            if (wide) {
                Column(
                    Modifier.width(150.dp).padding(paddings).padding(12.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    destinations.forEachIndexed { i, dest ->
                        val selected = i == tabIndex
                        val tint by animateColorAsState(if (selected) colorScheme.primary else colorScheme.onSurface, label = "nav")
                        Row(
                            Modifier.fillMaxWidth().background(
                                if (selected) tint.copy(alpha = .12f) else Color.Transparent, RoundedCornerShape(18.dp)
                            ).clickable { switchTab(i) }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(dest.icon, contentDescription = null, tint = tint)
                            Text(dest.label, color = tint, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxSize(),
                // 允许左右滑动切换（用户要求恢复）
                pageNestedScrollConnection = scrollBehavior.nestedScrollConnection,
                // 预组合相邻页：首次切到某页不再边动画边临时组装整页导致掉帧
                beyondViewportPageCount = 1
            ) { page ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = if (page == 2 || page == 3) 1200.dp else 800.dp)) {
                        when (page) {
                            0 -> HomePage(vm, ctx, paddings)
                            1 -> SharePage(vm, ctx, safPicker, fmLauncher, paddings)
                            2 -> TerminalPage(vm, ctx, paddings, active = pagerState.settledPage == 2)
                            3 -> LogPage(paddings, active = pagerState.settledPage == 3)
                            4 -> SettingsPage(vm, paddings, active = pagerState.settledPage == 4)
                        }
                    }
                }
            }
        }
    }
}

/** miuix 原生底栏（悬浮底栏关闭时的回退）。 */
@Composable
private fun MiuixBottomBar(
    items: List<NavigationItem>,
    tabIndex: Int,
    onSelected: (Int) -> Unit
) {
    val colorScheme = MiuixTheme.colorScheme
    NavigationBar(
        color = colorScheme.surface,
        content = {
            items.forEachIndexed { index, item ->
                NavigationBarItem(
                    modifier = Modifier.weight(1f),
                    icon = item.icon,
                    label = item.label,
                    selected = tabIndex == index,
                    onClick = { onSelected(index) }
                )
            }
        }
    )
}

// ---------------- 主页（全状态 KSU 大卡）----------------

@Composable
private fun HomePage(vm: PocViewModel, ctx: android.content.Context, paddings: PaddingValues) {
    val colorScheme = MiuixTheme.colorScheme
    val isDark = isAppDarkTheme()
    var lanIp by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    // 状态变化时重查（连上/切换 Wi-Fi 后回到主页即刷新）
    LaunchedEffect(vm.state) {
        lanIp = withContext(Dispatchers.IO) { resolveLanIp() }
    }
    // 进主页刷新 root 状态（重定向规则 + 私有存储权限）
    LaunchedEffect(vm.autoRedirect) { if (vm.autoRedirect) vm.refreshRootStates(ctx) }
    val running = vm.state == "RUNNING"
    val busy = vm.state == "STARTING" || vm.state == "EXTRACTING"
    val isError = vm.state == "ERROR"
    val isStopped = vm.state == "IDLE" || vm.state == "STOPPED"

    PageList(paddings) {
        // 状态大卡：所有状态都用 KSU 原版画法（巨型图标 + 溢出裁切 + 按压反馈）
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.defaultColors(
                    color = when {
                        running -> if (isDark) Color(0xFF1A3825) else Color(0xFFDFFAE4)
                        isError -> if (isDark) Color(0xFF3B1E1C) else Color(0xFFFDE0DC)
                        isStopped -> if (isDark) Color(0xFF3B1E1C) else Color(0xFFFDE0DC)
                        busy -> colorScheme.tertiaryContainer
                        else -> colorScheme.secondaryContainer
                    }
                ),
                onClick = {
                    when {
                        vm.legacyRootfs -> vm.openSettings(SettingsSection.DEBIAN)
                        vm.preflight != EngineController.Preflight.OK -> vm.startOobe()
                        isError -> vm.requestTab(3)
                        else -> vm.requestTab(1)
                    }
                },
                showIndication = true,
                pressFeedbackType = PressFeedbackType.Tilt
            ) {
                Box(modifier = Modifier.height(150.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .offset(27.dp, 31.dp),
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        Icon(
                            modifier = Modifier.size(110.dp),
                            imageVector = when {
                                running -> Icons.Rounded.CheckCircleOutline
                                isError -> Icons.Rounded.ErrorOutline
                                isStopped -> Icons.Rounded.HighlightOff
                                busy -> Icons.Rounded.Settings
                                else -> Icons.Rounded.PauseCircleOutline
                            },
                            tint = when {
                                // KSU HomeMiuix 原逻辑：只有开了 Monet 取色才用主题色，否则固定绿色
                                // （v15 及之前误写成按明暗模式判断，导致深色下对勾变成蓝色）
                                running -> if (AppThemeState.monet && AppThemeState.monetSupported) {
                                    colorScheme.primary.copy(alpha = 0.8f)
                                } else {
                                    Color(0xFF36D167)
                                }
                                isError -> Color(0xFFE53935)
                                isStopped -> Color(0xFFE53935)
                                busy -> colorScheme.primary.copy(alpha = 0.6f)
                                else -> colorScheme.onSurfaceVariantActions.copy(alpha = 0.4f)
                            },
                            contentDescription = null
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp, 14.dp),
                        contentAlignment = Alignment.TopStart
                    ) {
                        Column {
                            Text(
                                text = when {
                                    running -> "运行中"
                                    busy -> "启动中"
                                    isError -> "错误"
                                    isStopped -> "已停止"
                                    else -> "未运行"
                                },
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onBackground
                            )
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = when {
                                    running -> "端口 ${vm.port} · SMB3 已就绪"
                                    busy -> "正在启动 smbd…"
                                    isError -> "查看日志了解详情"
                                    vm.legacyRootfs -> "旧版 rootfs 待重置，无法启动"
                                    vm.preflight == EngineController.Preflight.NO_ROOTFS -> "尚未初始化，请先完成引导"
                                    vm.preflight == EngineController.Preflight.NO_SAMBA -> "Samba 未安装，请到终端执行安装"
                                    isStopped -> "打开「SMB 服务」开关开始共享"
                                    else -> "端口 ${vm.port} · 服务未启动"
                                },
                                fontSize = 15.sp,
                                color = colorScheme.onBackground
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }

        // SMB 和 SSH 是独立服务。即使 SMB 已停止，也要让用户看得见 SSH 监听状态。
        if (vm.sshStatus.busy) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    ArrowPreference(title = "SSH 远程终端", summary = vm.sshStatus.summary,
                        onClick = { vm.openSettings(SettingsSection.SSH) })
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }

        // 旧 rootfs 常驻警告：用户未重置前一直挂着
        if (vm.legacyRootfs) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.defaultColors(
                        color = if (isDark) Color(0xFF3B2A14) else Color(0xFFFFF3E0)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = Color(0xFFE68A00),
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "旧版 rootfs 待重置",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onBackground
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "环境标记缺失或不匹配，暂不能启动服务。重置前请先备份 Debian 内的数据。",
                                fontSize = 13.sp,
                                color = colorScheme.onBackground.copy(alpha = 0.75f)
                            )
                        }
                        TextButton(
                            text = "去重置",
                            onClick = {
                                vm.openSettings(SettingsSection.DEBIAN)
                            },
                            colors = ButtonDefaults.textButtonColorsPrimary()
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }

        item {
            SmallTitle(text = "连接信息")
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "局域网地址",
                    summary = lanIp ?: "未连接局域网",
                    startAction = { PreferenceIcon(Icons.Rounded.Wifi) },
                    onClick = {
                        val ip = lanIp
                        if (ip != null) {
                            runCatching {
                                ctx.getSystemService(android.content.ClipboardManager::class.java)
                                    ?.setPrimaryClip(android.content.ClipData.newPlainText("ip", ip))
                            }
                            Toast.makeText(ctx, "已复制 $ip", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }

        item { Spacer(Modifier.height(12.dp)) }

        item {
            SmallTitle(text = "快捷操作")
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    title = "SMB 服务",
                    summary = when {
                        running -> "运行中"
                        busy -> "启动中…"
                        isError -> "错误状态"
                        else -> "已停止"
                    },
                    startAction = { PreferenceIcon(Icons.Rounded.Storage) },
                    checked = running,
                    enabled = !busy && !vm.oobeBusy && !vm.savingAccount,
                    onCheckedChange = { want -> if (want) vm.start(ctx) else vm.stop(ctx) }
                )
            }
        }

        item { Spacer(Modifier.height(12.dp)) }

        // root 访问控制：单开关形态（重定向 + 私有存储访问）
        item {
            SmallTitle(text = "root 访问控制")
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    title = "端口重定向 (445 → 4450)",
                    summary = when (vm.redirectOn) {
                        true -> "已挂载，PC 可直连 \\\\IP；拨关即移除"
                        false -> "未挂载（仅 4450 端口可访问）"
                        null -> "需要 root 授权，按需开启"
                    },
                    startAction = { PreferenceIcon(Icons.Rounded.Terminal) },
                    checked = vm.redirectOn == true,
                    onCheckedChange = { want ->
                        vm.setRedirect(ctx, want) { msg ->
                            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }

    }
}

// ---------------- 共享页 ----------------

@Composable
private fun SharePage(
    vm: PocViewModel,
    ctx: android.content.Context,
    safPicker: androidx.activity.compose.ManagedActivityResultLauncher<Uri?, Uri?>,
    fmLauncher: androidx.activity.compose.ManagedActivityResultLauncher<Intent, androidx.activity.result.ActivityResult>,
    paddings: PaddingValues
) {
    val colorScheme = MiuixTheme.colorScheme

    PageList(paddings) {
        item { SmallTitle(text = "选择共享目录") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "内置文件管理器",
                    summary = "可浏览整个存储（含根目录）",
                    startAction = { PreferenceIcon(Icons.Rounded.Folder) },
                    onClick = { fmLauncher.launch(Intent(ctx, FilePickerActivity::class.java).apply {
                        putExtra(FilePickerActivity.EXTRA_INIT_PATH, vm.shareDir)
                    }) }
                )
                ArrowPreference(
                    title = "系统选择器 (SAF)",
                    summary = "安全限制：无法选择存储根目录",
                    startAction = { PreferenceIcon(Icons.Rounded.Storage) },
                    onClick = { safPicker.launch(null) }
                )
            }
        }

        item { Spacer(Modifier.height(12.dp)) }

        item { SmallTitle(text = "当前路径") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        vm.shareDirDisplay.ifBlank { "(默认应用私有目录)" },
                        fontSize = 14.sp,
                        color = colorScheme.onBackground
                    )
                    Spacer(Modifier.height(10.dp))
                    TextField(
                        value = vm.shareDirDisplay,
                        onValueChange = { vm.updateShareDirDisplay(it) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        text = "应用此路径",
                        onClick = { vm.setShareDirPath(vm.shareDirDisplay, ctx) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

    }
}

// ---------------- 终端页（proot 内执行命令）----------------

@Composable
private fun TerminalPage(
    vm: PocViewModel,
    ctx: android.content.Context,
    paddings: PaddingValues,
    active: Boolean
) {
    val colorScheme = MiuixTheme.colorScheme
    val session = remember { vm.shell(ctx) }
    val output: String by session.output.collectAsState()
    val running: Boolean by session.running.collectAsState()

    val ready = !vm.legacyRootfs && !vm.oobeBusy && vm.preflight.let {
        it == EngineController.Preflight.OK || it == EngineController.Preflight.NO_SAMBA
    }
    val listState = rememberLazyListState()
    val lines = remember(output) { output.lines() }
    fun submit() {
        if (!running || vm.preparingShell || !ready) return
        val cmd = vm.terminalInput
        if (!isSingleCommand(cmd) || vm.terminalPrefill != null) return
        session.sendCommand(cmd)
        vm.terminalInput = ""
    }

    // OOBE / 拦截弹窗预填的命令（只填不执行，用户按回车才跑）
    LaunchedEffect(active, vm.terminalPrefill) {
        vm.consumeTerminalPrefill(active)
    }
    if (active && vm.terminalPrefill != null && vm.terminalInput.isNotEmpty() && vm.terminalPrefill != vm.terminalInput) {
        ConfirmAction("替换未发送的命令？", "新的命令只会填入输入框，不会自动执行。", "替换",
            onDismiss = vm::cancelTerminalPrefill, onConfirm = { vm.consumeTerminalPrefill(true, replaceDraft = true) })
    }

    // 输出变化时自动滚到底部（终端习惯）
    LaunchedEffect(active, output, vm.followOutput) {
        if (active && vm.followOutput && output.isNotEmpty()) listState.scrollToItem(lines.lastIndex)
    }

    // 首次进入自动起会话（rootfs 未就绪时不起，由状态文案提示）
    LaunchedEffect(active, ready) {
        if (active && ready && !running) vm.prepareShell(ctx)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(paddings)
            .consumeWindowInsets(paddings)
            .imePadding()
    ) {
        // 顶部工具条
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when {
                    !ready -> "未初始化"
                    vm.preparingShell -> "准备中…"
                    running -> if (vm.followOutput) "已连接" else "已连接 · 滚动已暂停"
                    else -> "已停止"
                },
                fontSize = 13.sp,
                color = if (running) colorScheme.primary else colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.weight(1f)
            )
            TerminalMenu(vm, session, running, ready, active)
        }

        if (vm.preflight == EngineController.Preflight.NO_SAMBA) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (vm.dpkgPending) "dpkg 有待提交的记录。若安装仍在进行，请勿重复执行。" else "安装完成后会自动识别 Samba",
                    modifier = Modifier.weight(1f), fontSize = 13.sp,
                    color = colorScheme.onSurfaceVariantSummary)
                TextButton(text = if (vm.dpkgPending) "填入恢复命令" else "填入安装命令", onClick = { vm.openSambaTerminal() })
            }
        }

        // 输出区（黑底等宽）
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 12.dp),
            colors = CardDefaults.defaultColors(color = Color(0xFF0D1117))
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEndHaptic()
                    .overScrollVertical()
                    .padding(10.dp),
                overscrollEffect = null
            ) {
                items(lines) { line ->
                    SelectionContainer {
                        Text(line.ifEmpty { " " }, fontSize = 13.sp, color = Color(0xFFD0D7DE),
                            fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        // 输入行
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "❯",
                fontSize = 15.sp,
                color = colorScheme.primary,
                modifier = Modifier.padding(end = 6.dp)
            )
            TextField(
                value = vm.terminalInput,
                onValueChange = { if (isSingleCommand(it)) vm.terminalInput = it },
                singleLine = true,
                enabled = ready,
                textStyle = MiuixTheme.textStyles.body2.copy(color = colorScheme.onSurface, fontFamily = FontFamily.Monospace),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onSend = { submit() }),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            TextButton(
                text = if (vm.terminalInput.isEmpty()) "回车" else "执行",
                enabled = ready && running && !vm.preparingShell,
                onClick = { submit() }
            )
        }
    }
}

// ---------------- OOBE 全屏引导 ----------------

/** OOBE 第 3 步预填到终端的命令：用户按回车执行（用户主动从 Debian 源安装 Samba）。 */
private const val OOBE_INSTALL_CMD =
    "apt update && apt install -y samba && echo SMB_INSTALL_DONE"
private const val OOBE_RECOVER_CMD = "dpkg --configure -a && $OOBE_INSTALL_CMD"

/** OOBE 步骤编号（1~3；DONE 视为 3 已完成）。 */
private fun oobeStepIndex(oobe: PocViewModel.Oobe): Int = when (oobe) {
    PocViewModel.Oobe.EXTRACT -> 2
    PocViewModel.Oobe.INSTALL_SAMBA, PocViewModel.Oobe.DONE -> 3
    else -> 1
}

/** 三段式步骤指示条：当前步骤高亮、已完成步骤变绿，进度段之间用动画过渡。 */
@Composable
private fun OobeStepIndicator(current: Int) {
    val colorScheme = MiuixTheme.colorScheme
    val labels = listOf("获取 rootfs", "解压", "安装 Samba")
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEachIndexed { i, label ->
            val idx = i + 1
            val done = idx < current
            val active = idx == current
            val tint by animateColorAsState(when {
                done -> Color(0xFF279F62)
                active -> colorScheme.primary
                else -> colorScheme.onSurfaceVariantSummary
            }, label = "step-color")
            val size by animateFloatAsState(if (active) 1.12f else 1f, spring(), label = "step-size")
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // 圆点：完成显示对勾，当前高亮实心，未到空心
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .scale(size)
                        .background(if (done || active) tint else tint.copy(alpha = .12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (done) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircleOutline,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = "$idx",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) Color.White else tint
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = label,
                    fontSize = 11.sp,
                    color = tint
                )
            }
            if (i < labels.lastIndex) {
                Spacer(Modifier.width(8.dp))
                // 连接线：已完成段变绿
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = 16.dp)
                        .height(2.dp)
                        .background(
                            if (idx < current) Color(0xFF36D167)
                            else colorScheme.onSurfaceVariantActions.copy(alpha = 0.25f),
                            RoundedCornerShape(1.dp)
                        )
                )
                Spacer(Modifier.width(8.dp))
            }
        }
    }
}

@Composable
private fun OobeScreen(
    vm: PocViewModel,
    ctx: android.content.Context,
    importPicker: androidx.activity.compose.ManagedActivityResultLauncher<Array<String>, Uri?>
) {
    val colorScheme = MiuixTheme.colorScheme
    val insets = WindowInsets.systemBars.asPaddingValues()
    val step = if (vm.oobe == PocViewModel.Oobe.DONE) 4 else oobeStepIndex(vm.oobe)
    androidx.activity.compose.BackHandler { if (!vm.oobeBusy) vm.closeOobe() }
    // 入场：标题与内容依次淡入 + 上移（错落感）
    val titleAlpha = remember { Animatable(0f) }
    val contentAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        titleAlpha.animateTo(1f, tween(350))
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(120)
        contentAlpha.animateTo(1f, tween(420))
    }

    // 必须自己铺背景：OobeScreen 直接渲染在主题 content 上，没有 Scaffold 兜底，
    // 否则深色模式下文字（浅色 onBackground）会落在窗口白底上
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colorScheme.background
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .padding(insets)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.alpha(titleAlpha.value)) {
                Text(
                    text = "设置 DroidSMB",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onBackground,
                    modifier = Modifier.padding(start = 6.dp)
                )
                Spacer(Modifier.height(14.dp))
                Card(modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        OobeStepIndicator(current = step)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // 步骤内容：切换时新内容从右推入、旧内容向左退出
            AnimatedContent(
                targetState = vm.oobe,
                modifier = Modifier
                    .weight(1f)
                    .alpha(contentAlpha.value),
                transitionSpec = {
                    val forward = oobeStepIndex(targetState) >= oobeStepIndex(initialState)
                    val enter = slideInHorizontally(
                        animationSpec = tween(320)
                    ) { full -> if (forward) full / 6 else -full / 6 } +
                        fadeIn(tween(300))
                    val exit = slideOutHorizontally(
                        animationSpec = tween(300)
                    ) { full -> if (forward) -full / 3 else full / 3 } +
                        fadeOut(tween(220))
                    enter.togetherWith(exit)
                },
                label = "oobe-step"
            ) { oobe ->
                Column(modifier = Modifier.fillMaxSize()) {
                    OobeStepBody(oobe, vm, ctx, importPicker)
                }
            }
            if (vm.oobe != PocViewModel.Oobe.DONE && !vm.oobeBusy) {
                TextButton(text = "稍后继续", onClick = { vm.closeOobe() }, modifier = Modifier.fillMaxWidth())
            }
        }
        }
    }
}

/** 各步骤的具体内容（不含标题/指示条/底部按钮）。 */
@Composable
private fun OobeStepBody(
    oobe: PocViewModel.Oobe,
    vm: PocViewModel,
    ctx: android.content.Context,
    importPicker: androidx.activity.compose.ManagedActivityResultLauncher<Array<String>, Uri?>
) {
    val colorScheme = MiuixTheme.colorScheme
    // 正文独立滚动，退出按钮固定在外层。
    Column(
        modifier = Modifier
            .fillMaxSize()
            .scrollEndHaptic()
            .overScrollVertical()
            .verticalScroll(rememberScrollState(), overscrollEffect = null)
    ) {
    when (oobe) {
        PocViewModel.Oobe.DOWNLOAD, PocViewModel.Oobe.IMPORT -> {
            Text(
                text = "先准备 Debian 运行环境，再到终端安装 Samba。应用不内置这两个软件包。",
                fontSize = 15.sp,
                color = colorScheme.onBackground
            )
            Spacer(Modifier.height(20.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "从镜像下载",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Debian 12 · ARM64 · 约 90 MB。下载后校验 SHA-256，失败时自动换源。",
                        fontSize = 13.sp,
                        color = colorScheme.onBackground.copy(alpha = 0.7f)
                    )
                    Spacer(Modifier.height(12.dp))
                    if (!vm.oobeBusy) MirrorSelector(vm, ctx, inset = false)
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { vm.oobeDownload(ctx) },
                        enabled = !vm.oobeBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("下载并解压") }
                }
            }
            Spacer(Modifier.height(12.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "从本地导入",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "请选择来源可信的 Debian ARM64 rootfs.tar.xz。",
                        fontSize = 13.sp,
                        color = colorScheme.onBackground.copy(alpha = 0.7f)
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { importPicker.launch(arrayOf("*/*")) },
                        enabled = !vm.oobeBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("选择文件") }
                }
            }

            // 下载进度（下载中显示在卡片下方）
            if (vm.oobeBusy || vm.oobeDownloadDone > 0) {
                Spacer(Modifier.height(16.dp))
                Text(vm.oobeMessage, fontSize = 13.sp, color = colorScheme.onBackground.copy(alpha = 0.7f))
                if (vm.oobeDownloadTotal > 0) {
                    val pct by animateFloatAsState((vm.oobeDownloadDone.toFloat() / vm.oobeDownloadTotal).coerceIn(0f, 1f), tween(140), label = "download")
                    Spacer(Modifier.height(6.dp))
                    top.yukonga.miuix.kmp.basic.LinearProgressIndicator(
                        progress = pct,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${vm.oobeDownloadDone / 1024 / 1024} MB / ${vm.oobeDownloadTotal / 1024 / 1024} MB",
                        fontSize = 12.sp,
                        color = colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }
            }
        }

        PocViewModel.Oobe.EXTRACT -> {
            Text(
                text = vm.oobeMessage.ifBlank { "正在解压 rootfs…" },
                fontSize = 15.sp,
                color = colorScheme.onBackground
            )
            Spacer(Modifier.height(16.dp))
            val total = vm.oobeExtractTotal
            if (total > 0) {
                val pct by animateFloatAsState((vm.oobeExtractDone.toFloat() / total).coerceIn(0f, 1f), tween(180), label = "extract")
                top.yukonga.miuix.kmp.basic.LinearProgressIndicator(
                    progress = pct,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "${vm.oobeExtractDone / 1024 / 1024} MB / ${total / 1024 / 1024} MB",
                    fontSize = 13.sp,
                    color = colorScheme.onBackground.copy(alpha = 0.7f)
                )
            } else {
                top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator()
            }
        }

        PocViewModel.Oobe.INSTALL_SAMBA -> {
            Text(
                text = if (vm.preflight == EngineController.Preflight.OK)
                    "已自动检测到 Samba，初始化完成。"
                else if (vm.dpkgPending) "上次安装有未提交的记录。请先确认没有正在运行的安装任务，再恢复配置并继续安装 Samba。"
                else "rootfs 已就绪。请在终端里安装 Samba：",
                fontSize = 15.sp,
                color = colorScheme.onBackground
            )
            if (vm.preflight != EngineController.Preflight.OK) {
                Spacer(Modifier.height(12.dp))
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = vm.sambaInstallCommand,
                        fontSize = 13.sp,
                        color = colorScheme.onBackground,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "命令只会填入输入框。检查后点「执行」或按回车，安装完成时会自动更新状态。",
                    fontSize = 13.sp,
                    color = colorScheme.onBackground.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = { vm.openSambaTerminal() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("打开终端执行") }
            }
        }

        PocViewModel.Oobe.DONE -> {
            // 完成态：对勾缩放弹入
            val scale = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                scale.animateTo(
                    1f,
                    spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow
                    )
                )
            }
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircleOutline,
                    contentDescription = null,
                    tint = Color(0xFF36D167),
                    modifier = Modifier
                        .size(96.dp)
                        .scale(scale.value)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = "初始化完成",
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onBackground,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Samba 已安装。回到主页打开「SMB 服务」开关即可开始共享。" +
                    "在「设置 → SMB 账户与连接」查看账户，在「共享」选择目录。",
                fontSize = 15.sp,
                color = colorScheme.onBackground.copy(alpha = 0.8f)
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { vm.finishOobe() },
                modifier = Modifier.fillMaxWidth()
            ) { Text("回到主页") }
        }

        PocViewModel.Oobe.IDLE -> Unit
    }

    if (vm.oobeError.isNotBlank()) {
        Spacer(Modifier.height(12.dp))
        Text(text = vm.oobeError, fontSize = 14.sp, color = Color(0xFFE53935))
    }

    }
}

// ---------------- 旧 rootfs 警告 / 启动拦截弹窗 ----------------

/** 旧版打包 rootfs 警告：首次升级后弹，确定按钮 3 秒后才可点。 */
@Composable
private fun LegacyRootfsDialog(vm: PocViewModel, ctx: android.content.Context) {
    var countdown by androidx.compose.runtime.remember { mutableIntStateOf(3) }
    LaunchedEffect(Unit) {
        while (countdown > 0) {
            kotlinx.coroutines.delay(1000)
            countdown--
        }
    }
    OverlayDialog(
        show = true,
        title = "需要重置 rootfs",
        onDismissRequest = { /* 必须点确定，不允许点外部关闭 */ },
        content = {
            Column {
                Text(
                    text = "检测到已有的 Samba 文件，但 Debian 环境未通过当前版本的就绪检查。暂时无法启动 SMB 服务。\n\n" +
                        "如果刚刚中断安装，请先检查日志。若确认是旧版打包的环境，请先备份 Debian 内的文件和配置。" +
                        "重置会删除这些数据，之后需重新获取 Debian 并安装 Samba。\n\n" +
                        "点「我已了解」只会关闭提示，不会删除数据。",
                    fontSize = 14.sp,
                    color = MiuixTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        text = if (countdown > 0) "我已了解（${countdown}s）" else "我已了解",
                        enabled = countdown <= 0,
                        onClick = { vm.acknowledgeLegacy(ctx) }
                    )
                }
            }
        }
    )
}

/** 启动拦截弹窗：rootfs 未就绪 / Samba 未装 / 旧 rootfs 未重置。 */
@Composable
private fun StartBlockedDialog(vm: PocViewModel, ctx: android.content.Context, onDismiss: () -> Unit) {
    val pf = vm.preflight
    val (title, body) = when {
        vm.legacyRootfs -> "旧 rootfs 未重置" to "检测到 Samba 文件，但 Debian 环境未就绪。" +
            "请先检查日志并备份数据；若确认是旧版环境，可到「设置 → Debian 环境」重置后重新初始化。"
        pf == EngineController.Preflight.NO_ROOTFS -> "rootfs 未安装" to "需要先获取 Debian rootfs。点「去初始化」开始引导。"
        pf == EngineController.Preflight.NO_SAMBA -> "Samba 未安装" to "rootfs 已就绪，但 Samba 还没装。点「去终端」执行安装命令。"
        else -> "无法启动" to "请查看日志了解详情。"
    }
    OverlayDialog(
        show = true,
        title = title,
        onDismissRequest = onDismiss,
        content = {
            Column {
                Text(text = body, fontSize = 14.sp, color = MiuixTheme.colorScheme.onBackground)
                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(text = "取消", onClick = onDismiss)
                    Spacer(Modifier.width(8.dp))
                    when {
                        vm.legacyRootfs -> TextButton(
                            text = "去重置",
                            onClick = { onDismiss(); vm.openSettings(SettingsSection.DEBIAN) },
                            colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary()
                        )
                        pf == EngineController.Preflight.NO_ROOTFS -> TextButton(
                            text = "去初始化",
                            onClick = { onDismiss(); vm.startOobe() },
                            colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary()
                        )
                        pf == EngineController.Preflight.NO_SAMBA -> TextButton(
                            text = "去终端",
                            onClick = {
                                onDismiss()
                                vm.openSambaTerminal()
                            },
                            colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.textButtonColorsPrimary()
                        )
                        else -> TextButton(text = "确定", onClick = onDismiss)
                    }
                }
            }
        }
    )
}

// ---------------- 设置页 ----------------

@Composable
private fun MirrorSelector(vm: PocViewModel, ctx: android.content.Context, inset: Boolean = true) {
    // OOBE runs outside the main Scaffold, so use the window variant in both places.
    WindowDropdownPreference(
        title = "下载镜像",
        summary = if (vm.mirrorIndex < 0) "自动选择响应最快的可用镜像" else "首选镜像不可用时自动切换",
        items = remember { listOf("自动") + RootfsDownloader.mirrorNames },
        selectedIndex = vm.mirrorIndex + 1,
        insideMargin = if (inset) top.yukonga.miuix.kmp.basic.BasicComponentDefaults.InsideMargin
            else PaddingValues(vertical = 8.dp),
        onSelectedIndexChange = { vm.changeMirror(ctx, it - 1) },
    )
}

@Composable
internal fun DebianSettings(vm: PocViewModel, active: Boolean) {
    val ctx = LocalContext.current
    var resetDialog by remember(active) { mutableStateOf(false) }
    val shellRunning by vm.shell(ctx).running.collectAsState()
    val canReset = !vm.serviceBusy && !vm.sshStatus.busy && !vm.savingAccount && !vm.oobeBusy && !vm.preparingShell && !shellRunning
    ConfirmAction("重置 Debian 环境？", "将永久删除 rootfs 中的软件、配置和个人文件。应用的默认共享目录不会删除。",
        "确认重置", show = resetDialog, enabled = active && canReset, onDismiss = { resetDialog = false },
        onConfirm = { resetDialog = false; vm.resetRootfs(ctx) })

    Card(modifier = Modifier.fillMaxWidth()) { MirrorSelector(vm, ctx) }
    Spacer(Modifier.height(12.dp))
    RootfsActions(vm, canReset) { resetDialog = true }
}

@Composable
internal fun AppearanceSettings() {
    val ctx = LocalContext.current
    val colorScheme = MiuixTheme.colorScheme
    val dark = isAppDarkTheme()
    SmallTitle(text = "主题模式")
    TabRow(
        tabs = listOf("跟随系统", "浅色", "深色"),
        selectedTabIndex = AppThemeState.themeMode,
        onTabSelected = { AppThemeState.themeMode = it; AppThemeState.save(ctx) },
    )
    Spacer(Modifier.height(12.dp))
    Card(Modifier.fillMaxWidth()) {
        SwitchPreference(
            title = "启用 Monet 颜色",
            summary = if (AppThemeState.monetSupported) "取色跟随系统壁纸动态变化" else "需要 Android 12 及以上版本",
            enabled = AppThemeState.monetSupported,
            checked = AppThemeState.monet,
            onCheckedChange = { AppThemeState.monet = it; AppThemeState.save(ctx) },
            startAction = { PreferenceIcon(Icons.Rounded.Palette) },
        )
    }
    Spacer(Modifier.height(12.dp))
    SmallTitle(text = "界面效果")
    val unsupported = "当前设备不支持实时模糊（需 Android 13 及以上）"
    Card(Modifier.fillMaxWidth()) {
        SwitchPreference(
            title = "模糊",
            summary = if (AppThemeState.blurSupported) "模糊顶栏下方的内容" else unsupported,
            enabled = AppThemeState.blurSupported,
            startAction = { PreferenceIcon(Icons.Rounded.BlurOn) },
            checked = AppThemeState.enableBlur,
            onCheckedChange = { AppThemeState.enableBlur = it; AppThemeState.save(ctx) },
        )
        SwitchPreference(
            title = "悬浮底栏",
            summary = "将底部导航显示为悬浮栏",
            startAction = { PreferenceIcon(Icons.Rounded.Cottage) },
            checked = AppThemeState.floatingBottomBar,
            onCheckedChange = { AppThemeState.floatingBottomBar = it; AppThemeState.save(ctx) },
        )
        SwitchPreference(
            title = "液态玻璃",
            summary = when {
                !AppThemeState.blurSupported -> unsupported
                !AppThemeState.floatingBottomBar -> "请先开启悬浮底栏"
                else -> "为悬浮底栏添加玻璃折射效果"
            },
            enabled = AppThemeState.blurSupported && AppThemeState.floatingBottomBar,
            startAction = { PreferenceIcon(Icons.Rounded.WaterDrop) },
            checked = AppThemeState.glassEffect,
            onCheckedChange = { AppThemeState.glassEffect = it; AppThemeState.save(ctx) },
        )
    }
    Spacer(Modifier.height(12.dp))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("界面缩放", style = MiuixTheme.textStyles.body1, color = colorScheme.onSurface)
                Text("${(AppThemeState.pageScale * 100).toInt()}%", style = MiuixTheme.textStyles.body2,
                    color = colorScheme.onSurfaceVariantActions)
            }
            Slider(
                value = AppThemeState.pageScale,
                onValueChange = { AppThemeState.pageScale = it },
                onValueChangeFinished = { AppThemeState.save(ctx) },
                valueRange = 0.8f..1.1f,
            )
        }
    }
    SettingNote("当前：${if (dark) "深色" else "浅色"} · ${if (AppThemeState.monet) "Monet 动态取色" else "静态 Miuix 配色"}",
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
}

@Composable
private fun RootfsActions(vm: PocViewModel, canReset: Boolean, onReset: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val pf = vm.preflight
    SmallTitle(text = "rootfs 管理")
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(debianStatus(vm), fontSize = 13.sp,
                color = if (vm.legacyRootfs) Color(0xFFE68A00) else colors.onSurfaceVariantSummary)
            Button(onClick = { vm.startOobe() }, enabled = !vm.legacyRootfs && pf != null && !vm.oobeBusy,
                modifier = Modifier.fillMaxWidth()) {
                Text(when (pf) {
                    EngineController.Preflight.NO_ROOTFS -> "初始化 rootfs"
                    EngineController.Preflight.NO_SAMBA -> "安装 Samba（自动检测）"
                    EngineController.Preflight.OK -> "查看安装状态"
                    null -> "检查 rootfs 状态"
                })
            }
            TextButton(text = if (canReset) "重置 rootfs" else "请先停止 SMB、SSH 和终端，再重置",
                enabled = canReset && pf != null && (vm.legacyRootfs || pf != EngineController.Preflight.NO_ROOTFS),
                onClick = onReset, modifier = Modifier.fillMaxWidth())
            if (vm.oobeError.isNotBlank()) Text(vm.oobeError, color = colors.primary)
        }
    }
}
