// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

import android.app.Activity
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun AccountSettings(vm: PocViewModel, active: Boolean) {
    val ctx = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val saved = ShareAccount.username(ctx)
    var visible by remember(active) { mutableStateOf(false) }
    var editing by remember(active) { mutableStateOf(false) }
    val canEdit = !vm.serviceBusy && !vm.oobeBusy && !vm.savingAccount

    // Don't save the revealed password or input drafts in the Activity's Bundle.
    if (active) DisposableEffect(lifecycle) {
        val window = (ctx as? Activity)?.window
        val secure = WindowManager.LayoutParams.FLAG_SECURE
        val added = window != null && window.attributes.flags and secure == 0
        if (added) window.addFlags(secure)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) visible = false
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (added) window.clearFlags(secure)
        }
    }
    SmallTitle(text = "共享名 poc · 端口 ${vm.port}")
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SettingNote("用户名")
            Text(saved, color = colors.onSurface, style = MiuixTheme.textStyles.title4)
        }
        ArrowPreference(title = if (visible) "隐藏密码" else "查看密码", onClick = { visible = !visible })
        if (active && visible) {
            Text(ShareAccount.load(ctx).password, fontFamily = FontFamily.Monospace, color = colors.onSurface,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
        }
        if (!editing) TextButton(text = when {
            vm.savingAccount -> "正在保存…"
            vm.serviceBusy -> "请先停止 SMB 服务再修改"
            else -> "修改账户"
        }, enabled = canEdit, modifier = Modifier.fillMaxWidth(), onClick = { visible = false; editing = true })
    }
    if (editing) {
        Spacer(Modifier.height(12.dp))
        AccountEditor(vm, saved, canEdit, onClose = { editing = false; visible = false })
    }
    Spacer(Modifier.height(12.dp))
    SmallTitle(text = "Windows 连接")
    Card(Modifier.fillMaxWidth()) {
        SwitchPreference(title = "自动重定向 445 → 4450", summary = "开启服务时请求 root，停止时移除规则。支持自定义端口的客户端可直连 4450。",
            checked = vm.autoRedirect, enabled = !vm.serviceBusy, onCheckedChange = { vm.changeAutoRedirect(ctx, it) })
    }
}

@Composable
private fun AccountEditor(vm: PocViewModel, saved: String, canEdit: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(saved) }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var random by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    val changingPassword = password.isNotEmpty() || repeat.isNotEmpty()
    val error = when {
        !ShareAccount.validName(name) -> "用户名以小写字母开头，可含数字、_ 和 -，最多 31 位，不能使用保留名"
        changingPassword && !random -> ShareAccount.passwordError(password, repeat)
        else -> null
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingField("SMB 用户名", name, { name = it; failure = null }, KeyboardType.Ascii, canEdit)
            SwitchPreference(title = "改用随机密码", checked = random, enabled = canEdit,
                insideMargin = PaddingValues(vertical = 8.dp), onCheckedChange = {
                random = it; password = ""; repeat = ""; failure = null
            })
            if (!random) {
                SettingField("新密码 · 留空保留原密码", password, { password = it; failure = null }, KeyboardType.Password, canEdit)
                SettingField("确认新密码", repeat, { repeat = it; failure = null }, KeyboardType.Password, canEdit)
            }
            SettingNote(error ?: failure ?: "下次启动 SMB 时生效，不影响 SSH 登录。")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(text = "取消", onClick = onClose, enabled = !vm.savingAccount, modifier = Modifier.weight(1f))
                TextButton(text = "保存", colors = ButtonDefaults.textButtonColorsPrimary(), modifier = Modifier.weight(1f),
                    enabled = canEdit && error == null && (random || changingPassword || name != saved),
                    onClick = { confirm = true })
            }
        }
    }
    ConfirmAction("保存 SMB 账户？", "下次启动后，请用新凭据重新连接共享。" +
        if (random) "新随机密码可在本页查看。" else "", "确认保存", show = confirm, enabled = canEdit,
        onDismiss = { confirm = false }, onConfirm = {
        confirm = false
        val next = if (random) ShareAccount.randomPassword() else password.ifEmpty { null }
        vm.saveAccount(ctx, name, next) { message ->
            if (message == null) {
                onClose()
                Toast.makeText(ctx.applicationContext, "已保存，下次启动 SMB 时生效", Toast.LENGTH_SHORT).show()
            } else failure = message
        }
    })
}
