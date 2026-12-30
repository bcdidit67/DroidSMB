// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal enum class SettingsSection(val title: String) {
    INDEX("设置"), ACCOUNT("SMB 账户与连接"), SSH("SSH 远程终端"),
    TERMINAL("终端与快捷命令"), DEBIAN("Debian 环境"), APPEARANCE("外观与显示")
}

internal fun debianStatus(vm: PocViewModel) = when {
    vm.legacyRootfs -> "旧版 rootfs · 待重置"
    vm.preflight == EngineController.Preflight.NO_ROOTFS -> "尚未初始化"
    vm.preflight == EngineController.Preflight.NO_SAMBA -> "已安装 Debian · 待安装 Samba"
    vm.preflight == EngineController.Preflight.OK -> "Debian 和 Samba 已就绪"
    else -> "正在检查环境…"
}

@Composable
internal fun SettingsPage(vm: PocViewModel, paddings: PaddingValues, active: Boolean) {
    val section = vm.settingsSection
    BackHandler(enabled = active && section != SettingsSection.INDEX, onBack = vm::showSettingsIndex)
    val indexScroll = rememberLazyListState()
    SettingsTransition(section, Modifier.fillMaxSize().consumeWindowInsets(paddings).imePadding()) { page ->
        // AnimatedContent retains the outgoing composition during exit. Hide passwords and
        // dialogs immediately, and never start a second foreground effect for that page.
        val current = active && page == section
        val scroll = if (page == SettingsSection.INDEX) indexScroll else rememberLazyListState()
        PageList(paddings, state = scroll) {
            // Keep editors and their non-saveable drafts mounted when scrolled off screen.
            item {
                Column(Modifier.fillMaxWidth()) {
                    when (page) {
                        SettingsSection.INDEX -> SettingsIndex(vm)
                        SettingsSection.ACCOUNT -> AccountSettings(vm, current)
                        SettingsSection.SSH -> SshSettings(vm, current)
                        SettingsSection.TERMINAL -> TerminalSettings(vm, current)
                        SettingsSection.DEBIAN -> DebianSettings(vm, current)
                        SettingsSection.APPEARANCE -> AppearanceSettings()
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsIndex(vm: PocViewModel) {
    SmallTitle(text = "连接")
    Card(Modifier.fillMaxWidth()) {
        Category(vm, SettingsSection.ACCOUNT, Icons.Rounded.AccountCircle,
            "用户名、密码 · 端口 ${vm.port}" + if (vm.autoRedirect) " · 自动重定向" else "")
        Category(vm, SettingsSection.SSH, Icons.Rounded.Key, vm.sshStatus.summary)
    }
    Spacer(Modifier.height(12.dp))
    SmallTitle(text = "工具与环境")
    Card(Modifier.fillMaxWidth()) {
        Category(vm, SettingsSection.TERMINAL, Icons.Rounded.Terminal,
            "${vm.commands.size} 条快捷命令 · ${if (vm.followOutput) "跟随输出" else "暂停滚动"}")
        Category(vm, SettingsSection.DEBIAN, Icons.Rounded.Storage, debianStatus(vm))
        Category(vm, SettingsSection.APPEARANCE, Icons.Rounded.Palette,
            "${if (isAppDarkTheme()) "深色" else "浅色"} · 界面缩放 ${(AppThemeState.pageScale * 100).toInt()}%")
    }
}

@Composable
private fun Category(vm: PocViewModel, section: SettingsSection, icon: ImageVector, summary: String) {
    ArrowPreference(title = section.title, summary = summary,
        startAction = { PreferenceIcon(icon) }, onClick = { vm.openSettings(section) })
}

@Composable
internal fun SettingNote(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, style = MiuixTheme.textStyles.footnote1,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
}

@Composable
internal fun SettingField(
    label: String, value: String, onChange: (String) -> Unit,
    kind: KeyboardType = KeyboardType.Text, enabled: Boolean = true, wrap: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Long labels (especially key/port requirements) must wrap instead of being clipped.
        SettingNote(label)
        TextField(value = value, onValueChange = onChange, enabled = enabled,
            singleLine = !wrap, maxLines = if (wrap) 4 else 1,
            textStyle = MiuixTheme.textStyles.body1.copy(color = MiuixTheme.colorScheme.onSurface),
            keyboardOptions = KeyboardOptions(keyboardType = kind, autoCorrectEnabled = false),
            visualTransformation = if (kind == KeyboardType.Password) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label })
    }
}

@Composable
internal fun ConfirmAction(
    title: String, body: String, action: String, show: Boolean = true, enabled: Boolean = true,
    onDismiss: () -> Unit, onConfirm: () -> Unit,
) {
    OverlayDialog(show = show, title = title, summary = body, onDismissRequest = onDismiss, content = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(text = "取消", modifier = Modifier.weight(1f), onClick = onDismiss)
            TextButton(text = action, modifier = Modifier.weight(1f), enabled = show && enabled,
                onClick = onConfirm, colors = ButtonDefaults.textButtonColorsPrimary())
        }
    })
}
