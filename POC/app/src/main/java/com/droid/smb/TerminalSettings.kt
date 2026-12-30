// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.menu.OverlayIconDropdownMenu
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

@Composable
internal fun TerminalMenu(vm: PocViewModel, session: ProotShellSession, running: Boolean, ready: Boolean, active: Boolean) {
    val ctx = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val focus = LocalFocusManager.current
    val commands = vm.commands
    val actions = DropdownEntry(listOf(
        DropdownItem(text = if (running) "停止终端" else "启动终端", enabled = ready && !vm.preparingShell,
            onClick = { if (running) session.stop() else vm.prepareShell(ctx) }),
        DropdownItem(text = "Ctrl+C", enabled = running, onClick = { session.sendCtrlC() }),
        DropdownItem(text = "清屏", onClick = { session.clear() }),
        DropdownItem(text = if (vm.followOutput) "暂停滚动" else "跟随输出",
            onClick = { vm.changeFollowOutput(ctx, !vm.followOutput) }),
        DropdownItem(text = "管理快捷命令", summary = if (commands.isEmpty()) null else "下方命令仅填入，不执行",
            onClick = { vm.openSettings(SettingsSection.TERMINAL) }),
    ))
    val shortcuts = DropdownEntry(commands.map { item ->
        DropdownItem(text = item.label, enabled = ready, onClick = { vm.openTerminal(item.line) })
    })
    // Miuix hosts the scrollable list above the pager and drops empty groups. Reset its
    // internal open state when the pager keeps this page composed but no longer active.
    key(active) {
        OverlayIconDropdownMenu(
            entries = listOf(actions, shortcuts),
            enabled = active,
            collapseOnSelection = true,
            onExpandedChange = { if (it) focus.clearFocus() },
            backgroundColor = colors.surfaceContainer,
            minHeight = 48.dp,
        ) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("快捷", style = MiuixTheme.textStyles.body1, color = colors.onSurface)
                DropdownArrowEndAction(actionColor = colors.onSurfaceVariantActions)
            }
        }
    }
}

@Composable
internal fun TerminalSettings(vm: PocViewModel, active: Boolean) {
    val ctx = LocalContext.current
    val commands = vm.commands
    var editing by remember(active) { mutableStateOf<Int?>(null) }
    var restoring by remember(active) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        SwitchPreference(title = "跟随输出", summary = "收到新输出时滚动到底部", checked = vm.followOutput,
            onCheckedChange = { vm.changeFollowOutput(ctx, it) })
    }
    Spacer(Modifier.height(12.dp))
    SmallTitle(text = "快捷命令 · ${commands.size}/${TerminalCommand.LIMIT}")
    Card(Modifier.fillMaxWidth()) {
        if (commands.size < TerminalCommand.LIMIT) {
            ArrowPreference(title = "添加快捷命令", onClick = { editing = commands.size })
        }
        commands.forEachIndexed { index, command ->
            ArrowPreference(title = command.label, summary = command.line, onClick = { editing = index })
        }
    }
    SettingNote("终端「快捷」只填入命令，不会执行。点上面的命令可编辑或删除。请勿保存密码或密钥。",
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
    TextButton(text = "恢复默认命令", enabled = commands != TerminalCommand.defaults,
        onClick = { restoring = true }, modifier = Modifier.fillMaxWidth())
    ConfirmAction("恢复默认命令？", "将替换当前的快捷命令列表。", "恢复", show = restoring,
        onDismiss = { restoring = false }, onConfirm = { vm.saveCommands(ctx, TerminalCommand.defaults); restoring = false })
    editing?.let { index ->
        CommandEditor(commands, index, onDismiss = { editing = null }) { updated ->
            vm.saveCommands(ctx, updated)
            editing = null
        }
    }
}

@Composable
private fun CommandEditor(commands: List<TerminalCommand>, index: Int, onDismiss: () -> Unit, onSave: (List<TerminalCommand>) -> Unit) {
    val initial = commands.getOrNull(index)
    var label by remember { mutableStateOf(initial?.label.orEmpty()) }
    var line by remember { mutableStateOf(initial?.line.orEmpty()) }
    var deleting by remember { mutableStateOf(false) }
    val item = TerminalCommand(label.trim(), line)
    val error = item.error() ?: if (commands.indices.any { it != index && commands[it].label == item.label }) "已有同名命令" else null
    if (deleting) {
        ConfirmAction("删除快捷命令？", "将从快捷菜单移除「${initial?.label}」。", "删除",
            onDismiss = { deleting = false }, onConfirm = { onSave(commands.toMutableList().apply { removeAt(index) }) })
        return
    }
    OverlayDialog(show = true, title = if (initial == null) "添加快捷命令" else "编辑快捷命令", onDismissRequest = onDismiss, content = {
        Column(Modifier.heightIn(max = 460.dp).overScrollVertical()
            .verticalScroll(rememberScrollState(), overscrollEffect = null), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingField("名称", label, { label = it })
            SettingField("单行命令", line, { line = it }, wrap = true)
            if (error != null) SettingNote(error)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (initial != null) TextButton(text = "删除", modifier = Modifier.weight(1f), onClick = { deleting = true })
                TextButton(text = "取消", modifier = Modifier.weight(1f), onClick = onDismiss)
                TextButton(text = "保存", modifier = Modifier.weight(1f), enabled = error == null, colors = ButtonDefaults.textButtonColorsPrimary(), onClick = {
                    onSave(commands.toMutableList().apply { if (initial == null) add(item) else this[index] = item })
                })
            }
        }
    })
}
