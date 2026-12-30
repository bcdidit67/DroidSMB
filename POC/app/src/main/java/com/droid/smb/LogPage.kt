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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
internal fun LogPage(paddings: PaddingValues, active: Boolean) {
    val colors = MiuixTheme.colorScheme
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var module by rememberSaveable { mutableStateOf<LogHub.Module?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var issuesOnly by rememberSaveable { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf<LogHub.Snapshot?>(null) }

    // Pager 会预组合相邻页。只在可见且 Activity 位于前台时读文件，不依赖 SMB 引擎。
    LaunchedEffect(active, paused, lifecycle, context) {
        if (!active || paused) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val reader = withContext(Dispatchers.IO) { LogHub.reader(context) }
            while (isActive) {
                snapshot = withContext(Dispatchers.IO) { reader.read() }
                delay(1_500)
            }
        }
    }

    val current = snapshot
    val visible = remember(current, module, query, issuesOnly) {
        val keyword = query.trim()
        current?.records.orEmpty().filter { it.matches(module, keyword, issuesOnly) }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().scrollEndHaptic().overScrollVertical().padding(horizontal = 12.dp),
        contentPadding = paddings,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        overscrollEffect = null
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        item(key = "filters") {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = (if (paused) "已暂停" else "今日日志") + " · ${visible.size} 条",
                            modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp, color = colors.onSurface
                        )
                        TextButton(text = if (paused) "继续刷新" else "暂停刷新", onClick = { paused = !paused })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip("全部", module == null) { module = null }
                        LogHub.Module.entries.forEach { choice ->
                            FilterChip(choice.tag, module == choice) { module = choice }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LogSearch(query, { query = it.take(128) }, Modifier.weight(1f))
                        FilterChip("仅看异常", issuesOnly) { issuesOnly = !issuesOnly }
                    }
                }
            }
        }
        if (current != null) {
            item(key = "summary") {
                Text(
                    "${current.day} · 每个模块最多 ${LogHub.MAX_RECORDS} 条，最新在前",
                    modifier = Modifier.padding(horizontal = 8.dp),
                    fontSize = 12.sp, color = colors.onSurfaceVariantSummary
                )
            }
            if (current.unreadable.isNotEmpty()) {
                item { Text("读取失败：${current.unreadable.joinToString { it.tag }}", color = colors.primary) }
            }
        }
        if (visible.isEmpty()) {
            item {
                Text(
                    text = when {
                        current == null -> if (paused) "继续刷新以读取日志" else "正在读取日志…"
                        current.records.isEmpty() -> "今天暂无可显示的日志"
                        else -> "没有匹配的日志，请调整筛选条件"
                    },
                    modifier = Modifier.padding(12.dp), fontSize = 14.sp, color = colors.onSurfaceVariantSummary
                )
            }
        }
        items(visible, key = { "${it.module.tag}:${it.stamp}:${it.offset}" }) { record ->
            LogRecord(record)
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Text(
        text = label, fontSize = 13.sp,
        color = if (selected) colors.primary else colors.onSurface,
        modifier = Modifier.clip(RoundedCornerShape(14.dp))
            .background(if (selected) colors.primary.copy(alpha = 0.14f) else colors.surfaceContainer)
            .selectable(selected, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 10.dp)
    )
}

@Composable
private fun LogSearch(query: String, onChange: (String) -> Unit, modifier: Modifier) {
    val colors = MiuixTheme.colorScheme
    val focus = LocalFocusManager.current
    BasicTextField(
        value = query, onValueChange = onChange, modifier = modifier,
        singleLine = true, textStyle = TextStyle(fontSize = 14.sp, color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() })
    ) { field ->
        Row(
            Modifier.fillMaxWidth().background(colors.surfaceContainer, RoundedCornerShape(14.dp))
                .padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Search, contentDescription = "搜索日志", tint = colors.onSurfaceVariantSummary,
                modifier = Modifier.size(18.dp))
            Box(Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 12.dp)) {
                if (query.isEmpty()) Text("搜索日志", fontSize = 14.sp, color = colors.onSurfaceVariantSummary)
                field()
            }
            if (query.isNotEmpty()) {
                Icon(Icons.Rounded.Close, contentDescription = "清空搜索", tint = colors.onSurface,
                    modifier = Modifier.clickable { onChange("") }.padding(10.dp).size(18.dp))
            }
        }
    }
}

@Composable
private fun LogRecord(record: LogHub.Record) {
    val colors = MiuixTheme.colorScheme
    val accent = when (record.level) {
        LogHub.Level.ERROR -> if (isAppDarkTheme()) Color(0xFFFF8C87) else Color(0xFFB3261E)
        LogHub.Level.WARN -> if (isAppDarkTheme()) Color(0xFFFFBF67) else Color(0xFF975000)
        else -> colors.onSurfaceVariantSummary
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        SelectionContainer {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${record.time}  ·  ${record.module.tag}  ·  ${record.level}",
                    fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = accent)
                Text(record.event, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                if (record.detail.isNotEmpty()) {
                    Text(record.detail, fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = colors.onSurface)
                }
            }
        }
    }
}
