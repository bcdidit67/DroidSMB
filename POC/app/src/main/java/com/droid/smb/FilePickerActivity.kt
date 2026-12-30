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

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import java.io.File
import java.util.concurrent.TimeUnit

/** 目录条目（普通读取或 su 提权读取的统一结果）。 */
private data class DirEntry(
    val name: String,
    val isDir: Boolean,
    val sizeBytes: Long,
    val viaSu: Boolean = false
)

/** 目录扫描结果。loaded=false 表示仍在扫描（UI 显示"读取中"）。 */
private data class DirScan(
    val entries: List<DirEntry> = emptyList(),
    val readable: Boolean = false,
    val usedSu: Boolean = false,
    val loaded: Boolean = false,
    val suDetail: String? = null
)

/**
 * 内置文件管理器（目录选择器），使用本项目的矢量图标。
 *
 * 读取层级：
 * 1. File API（应用自身权限：/storage/emulated/0 全量 + 自己私有目录）
 * 2. 失败且设备有 root → `su -c ls -la` 提权读取（/data 等系统目录）
 * 3. 都失败 → 明确提示"无法读取"，不会静默显示空列表
 */
class FilePickerActivity : ComponentActivity() {

    companion object {
        const val EXTRA_RESULT_PATH = "extra_result_path"
        const val EXTRA_INIT_PATH = "extra_init_path"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MiuixApp {
                PickerRoot(onResult = {
                    setResult(Activity.RESULT_OK, Intent().apply { putExtra(EXTRA_RESULT_PATH, it) })
                    finish()
                })
            }
        }
    }
}

/** su 读取结果：entries=null 表示失败，detail 携带诊断信息（退出码/原始输出片段）。 */
private class SuResult(val entries: List<DirEntry>?, val detail: String)

/**
 * 用 su 读取目录（toybox ls -la 长格式解析）。失败/超时返回 entries=null。
 * 读流放独立线程 + waitFor 超时：/data/user/0 有 700+ 条目（~45KB 输出），
 * 「先 waitFor 再读流」会在管道缓冲区填满后与 su 互相等待而死锁。
 * 必须检查退出码：su 被拒绝时输出 denial 文本且退出码非 0，若只解析文本
 * 会得到空列表并被误判为"成功读取"（上一版 0 条目假象的根因）。
 */
private fun suList(dir: String): SuResult {
    val p = try {
        ProcessBuilder("su", "-c", "ls -la '$dir'")
            .redirectErrorStream(true)
            .start()
    } catch (e: Exception) {
        return SuResult(null, "无法启动 su：${e.message}")
    }
    var out = ""
    val t = Thread {
        runCatching { out = p.inputStream.bufferedReader().readText() }
    }
    t.start()
    if (!p.waitFor(10, TimeUnit.SECONDS)) {
        p.destroyForcibly(); t.join(2000)
        return SuResult(null, "su 执行超时（可能正在等待 root 授权弹窗）")
    }
    t.join(2000)
    val code = p.exitValue()
    if (code != 0) {
        return SuResult(null, "su 退出码 $code：${out.trim().take(160).ifBlank { "（无输出）" }}")
    }
    val parsed = out.lines().mapNotNull { line ->
        // 形如：drwxr-xr-x 2 root root 4096 2026-01-01 10:00 name（l 开头为符号链接）
        val m = Regex("^([dl-])[rwx-]{9}\\s+\\d+\\s+\\S+\\s+\\S+\\s+(\\d+)\\s+\\d{4}-\\d\\d-\\d\\d\\s+\\d\\d:\\d\\d\\s+(.+)$")
            .find(line.trim()) ?: return@mapNotNull null
        val name = m.groupValues[3].substringBefore(" -> ")
        if (name == "." || name == "..") return@mapNotNull null
        DirEntry(
            name = name,
            isDir = m.groupValues[1] != "-",
            sizeBytes = m.groupValues[2].toLongOrNull() ?: 0L,
            viaSu = true
        )
    }
    if (parsed.isEmpty() && out.isNotBlank()) {
        return SuResult(null, "su 输出无法解析：${out.trim().take(160)}")
    }
    return SuResult(parsed, "")
}

@Composable
private fun PickerRoot(onResult: (String) -> Unit) {
    val ctx = LocalContext.current
    val initPath = (ctx as? Activity)?.intent?.getStringExtra(FilePickerActivity.EXTRA_INIT_PATH)
    var path by remember {
        mutableStateOf(
            if (!initPath.isNullOrBlank() && File(initPath).isDirectory) initPath
            else Environment.getExternalStorageDirectory().absolutePath
        )
    }
    var refreshKey by mutableIntStateOf(0)
    var showMkdir by remember { mutableStateOf(false) }
    var mkdirName by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    // 从系统设置授权页返回时自动重查
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val hasStoragePerm = remember(refreshKey) { Environment.isExternalStorageManager() }

    // 扫描：普通读取 → su 回退（协程异步，避免大目录 / su 授权等待卡主线程）
    var scan by remember(path) { mutableStateOf(DirScan(loaded = false)) }
    LaunchedEffect(path, refreshKey, hasStoragePerm) {
        scan = DirScan(loaded = false)
        val result = withContext(Dispatchers.IO) {
            val f = File(path)
            val plain = runCatching { f.listFiles() }.getOrNull()
            if (plain != null) {
                DirScan(
                    entries = plain.map { DirEntry(it.name, it.isDirectory, it.length()) }
                        .sortedWith(compareByDescending<DirEntry> { it.isDir }.thenBy { it.name.lowercase() }),
                    readable = true,
                    usedSu = false,
                    loaded = true
                )
            } else {
                val viaSu = suList(path)
                DirScan(
                    entries = (viaSu.entries ?: emptyList())
                        .sortedWith(compareByDescending<DirEntry> { it.isDir }.thenBy { it.name.lowercase() }),
                    readable = viaSu.entries != null,
                    usedSu = true,
                    loaded = true,
                    suDetail = viaSu.detail.ifBlank { null }
                )
            }
        }
        scan = result
    }

    // 当前目录是否在共享存储内（之外的目录 smbd 未必有权访问，选择时警告）
    val inSharedStorage = path.startsWith(Environment.getExternalStorageDirectory().absolutePath)

    // 快捷存储导航：根目录 / 应用数据 / 内部存储 / 外接存储（OTG、SD 卡自动识别）
    val storageShortcuts = remember(refreshKey) {
        buildList {
            add("/" to "根目录")
            add("/data" to "应用数据")
            add(Environment.getExternalStorageDirectory().absolutePath to "内部存储")
            runCatching {
                val sm = ctx.getSystemService(android.content.Context.STORAGE_SERVICE) as android.os.storage.StorageManager
                sm.storageVolumes.filter { it.isRemovable }.forEach { v ->
                    val dir = v.getDirectory()
                    val label = runCatching { v.getDescription(ctx) }.getOrNull()
                        ?: dir?.absolutePath?.substringAfterLast('/')
                        ?: "外部存储"
                    dir?.absolutePath?.let { add(it to label) }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = path.substringAfterLast('/').ifBlank { "根目录" },
                navigationIcon = {
                    IconButton(onClick = { (ctx as? Activity)?.finish() }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回上一页",
                            tint = MiuixTheme.colorScheme.onBackground
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showSearch = !showSearch; if (!showSearch) query = "" }) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = "搜索",
                            tint = MiuixTheme.colorScheme.onBackground
                        )
                    }
                    IconButton(onClick = {
                        File(path).parentFile?.absolutePath?.let { path = it }
                    }) {
                        Icon(
                            Icons.Rounded.ArrowUpward,
                            contentDescription = "向上一级",
                            tint = MiuixTheme.colorScheme.onBackground
                        )
                    }
                    IconButton(onClick = { showMkdir = true }) {
                        Icon(
                            Icons.Rounded.CreateNewFolder,
                            contentDescription = "新建文件夹",
                            tint = MiuixTheme.colorScheme.onBackground
                        )
                    }
                },
                color = MiuixTheme.colorScheme.surface
            )
        },
        bottomBar = {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .windowInsetsPadding(WindowInsets.navigationBars),
                colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surface)
            ) {
                TextButton(
                    text = if (inSharedStorage) "选择此目录" else "仍要共享此目录",
                    onClick = { onResult(path) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp)
                )
            }
        }
    ) { paddings ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddings)
        ) {
            // 快捷存储导航（MT 管理器式：一键跳根目录/内部存储/外接设备）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                storageShortcuts.forEach { (p, label) ->
                    Card(
                        onClick = { path = p },
                        colors = CardDefaults.defaultColors(
                            color = if (path == p) MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)
                            else MiuixTheme.colorScheme.surface
                        )
                    ) {
                        Text(
                            label,
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // 搜索框（顶栏搜索按钮开关）
            if (showSearch) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(text = "取消", onClick = { showSearch = false; query = "" })
                }
            }

            // 权限引导卡
            if (!hasStoragePerm) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    ArrowPreference(
                        title = "需要「所有文件访问」权限",
                        summary = "点击前往系统设置授权",
                        onClick = {
                            runCatching {
                                ctx.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                        Uri.parse("package:${ctx.packageName}")
                                    )
                                )
                            }.onFailure {
                                Toast.makeText(ctx, "无法打开设置", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }

            // 读取状态条：读取中 / su 提权 / 不可读（含诊断详情）
            if (!scan.loaded) {
                Text(
                    "读取中…",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            } else if (scan.readable && scan.usedSu) {
                Text(
                    "已通过 root (su) 读取此目录",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            } else if (!scan.readable) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "无法读取此目录",
                            fontSize = 15.sp,
                            color = MiuixTheme.colorScheme.onBackground
                        )
                        Text(
                            scan.suDetail ?: "应用权限不足",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        Text(
                            "若设备已 root，请在 KernelSU/Magisk 中为本应用授权 su 后返回（自动刷新）",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            } else if (scan.entries.isEmpty()) {
                Text(
                    "（空目录）",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            Text(
                path,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val displayEntries =
                if (query.isBlank()) scan.entries
                else scan.entries.filter { it.name.contains(query, ignoreCase = true) }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEndHaptic()
                    .overScrollVertical(),
                overscrollEffect = null
            ) {
                items(displayEntries, key = { it.name }) { e ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        onClick = {
                            if (e.isDir) {
                                path = if (path.endsWith("/")) path + e.name else "$path/${e.name}"
                            } else {
                                Toast.makeText(ctx, "这是文件，请选择目录", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Image(
                                painter = painterResource(pickIcon(path, e)),
                                contentDescription = null,
                                modifier = Modifier.size(34.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    e.name,
                                    fontSize = 16.sp,
                                    color = MiuixTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    if (e.isDir) "目录"
                                    else Formatter.formatFileSize(ctx, e.sizeBytes),
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    if (showMkdir) {
        OverlayDialog(
            show = true,
            title = "新建文件夹",
            summary = null,
            onDismissRequest = { showMkdir = false },
            content = {
                TextField(
                    value = mkdirName,
                    onValueChange = { mkdirName = it },
                    singleLine = true,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
                Row(horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(
                        text = "取消",
                        onClick = { showMkdir = false },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(20.dp))
                    TextButton(
                        text = "创建",
                        onClick = {
                            val name = mkdirName.trim()
                            if (name.isNotBlank()) {
                                val target = if (path.endsWith("/")) path + name else "$path/$name"
                                val ok = runCatching { File(target).mkdirs() }.getOrDefault(false) ||
                                        runCatching {
                                            val p = ProcessBuilder("su", "-c", "mkdir -p '$target'")
                                                .redirectErrorStream(true).start()
                                            p.waitFor(); p.exitValue() == 0
                                        }.getOrDefault(false)
                                Toast.makeText(ctx, if (ok) "已创建 $name" else "创建失败", Toast.LENGTH_SHORT).show()
                                if (ok) refreshKey++
                            }
                            mkdirName = ""
                            showMkdir = false
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        )
    }
}

/** 按目录名或文件类型选择图标。 */
private fun pickIcon(parentPath: String, e: DirEntry): Int {
    if (e.isDir) {
        val s = Environment.getExternalStorageDirectory().absolutePath
        val full = if (parentPath.endsWith("/")) parentPath + e.name else "$parentPath/${e.name}"
        return when {
            full == s -> R.drawable.ic_fm_folder
            full == "$s/DCIM" || full == "$s/Pictures" -> R.drawable.ic_fm_pictures
            full == "$s/Download" -> R.drawable.ic_fm_downloads
            full == "$s/Documents" -> R.drawable.ic_fm_documents
            full == "$s/Music" -> R.drawable.ic_fm_music
            full == "$s/Movies" || full == "$s/Videos" -> R.drawable.ic_fm_videos
            full == "$s/Android" || full == "$s/Android/data" -> R.drawable.ic_fm_network
            e.name.equals("Download", true) -> R.drawable.ic_fm_downloads
            e.name.equals("DCIM", true) || e.name.equals("Pictures", true) -> R.drawable.ic_fm_pictures
            e.name.equals("Documents", true) -> R.drawable.ic_fm_documents
            e.name.equals("Music", true) -> R.drawable.ic_fm_music
            e.name.equals("Movies", true) || e.name.equals("Videos", true) -> R.drawable.ic_fm_videos
            else -> R.drawable.ic_fm_folder
        }
    }
    val n = e.name.lowercase()
    return when {
        n.endsWith(".txt") || n.endsWith(".md") || n.endsWith(".log") -> R.drawable.ic_fm_text
        n.endsWith(".jpg") || n.endsWith(".png") || n.endsWith(".webp") || n.endsWith(".gif") ||
                n.endsWith(".jpeg") || n.endsWith(".heic") -> R.drawable.ic_fm_image
        n.endsWith(".mp3") || n.endsWith(".flac") || n.endsWith(".wav") || n.endsWith(".ogg") -> R.drawable.ic_fm_audio
        n.endsWith(".mp4") || n.endsWith(".mkv") || n.endsWith(".mov") || n.endsWith(".webm") -> R.drawable.ic_fm_video
        n.endsWith(".apk") -> R.drawable.ic_fm_program
        n.endsWith(".zip") || n.endsWith(".7z") || n.endsWith(".rar") ||
                n.endsWith(".tar") || n.endsWith(".gz") || n.endsWith(".xz") -> R.drawable.ic_fm_text
        n.endsWith(".json") || n.endsWith(".xml") || n.endsWith(".yaml") || n.endsWith(".yml") ||
                n.endsWith(".ini") || n.endsWith(".conf") || n.endsWith(".toml") -> R.drawable.ic_fm_config
        else -> R.drawable.ic_fm_file
    }
}
