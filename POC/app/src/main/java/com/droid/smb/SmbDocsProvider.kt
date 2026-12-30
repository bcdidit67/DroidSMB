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

import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import java.io.File
import java.io.FileNotFoundException

/**
 * DroidSMB 私有存储的 DocumentsProvider。
 *
 * 注册后，任何使用系统 SAF「打开文档」选择器的第三方 App
 * 都会在侧栏看到「DroidSMB」条目，可浏览/读写本 App 私有存储
 * （files 目录：share、logs、rootfs）。
 *
 * 配置以本机「能正常显示」的第三方 provider（DroidDeck）为模板实测比对得出：
 * - document_id 使用绝对路径（与 DroidDeck 一致）
 * - summary 为 NULL（界面会按 available_bytes 自动显示可用空间）
 * - root flags = LOCAL_ONLY | SUPPORTS_SEARCH | SUPPORTS_IS_CHILD（25）
 * - root mime_types 为全类型通配（不写会按调用方类型过滤掉）
 * - provider 必须声明 MANAGE_DOCUMENTS（否则系统 ProvidersCache 拒绝加载）
 */
class SmbDocsProvider : DocumentsProvider() {

    companion object {
        private val DEFAULT_ROOT_PROJECTION = arrayOf(
            Root.COLUMN_ROOT_ID,
            Root.COLUMN_DOCUMENT_ID,
            Root.COLUMN_TITLE,
            Root.COLUMN_SUMMARY,
            Root.COLUMN_ICON,
            Root.COLUMN_FLAGS,
            Root.COLUMN_MIME_TYPES,
            Root.COLUMN_AVAILABLE_BYTES
        )

        private val DEFAULT_DOCUMENT_PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_SUMMARY,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_SIZE,
            Document.COLUMN_FLAGS
        )
    }

    private lateinit var baseDir: File

    override fun onCreate(): Boolean {
        baseDir = File(requireNotNull(context).filesDir.absolutePath).canonicalFile
        return true
    }

    // ---------------- roots ----------------

    override fun queryRoots(projection: Array<out String>?): Cursor {
        android.util.Log.i(
            "SmbDocsProvider",
            "queryRoots called, callerUid=${android.os.Binder.getCallingUid()}"
        )
        val cols = projection ?: DEFAULT_ROOT_PROJECTION
        val cursor = MatrixCursor(cols)

        // 与 DroidDeck（本机显示正常的第三方 provider）完全一致的位组合：
        // SUPPORTS_CREATE | SUPPORTS_SEARCH | SUPPORTS_IS_CHILD = 25（无 LOCAL_ONLY）
        val values = mapOf(
            Root.COLUMN_ROOT_ID to "droid",
            Root.COLUMN_DOCUMENT_ID to baseDir.absolutePath,
            Root.COLUMN_TITLE to requireNotNull(context).let { it.applicationInfo.loadLabel(it.packageManager) },
            Root.COLUMN_SUMMARY to null,
            Root.COLUMN_ICON to R.drawable.ic_fm_folder,
            Root.COLUMN_FLAGS to (Root.FLAG_SUPPORTS_CREATE or Root.FLAG_SUPPORTS_SEARCH or Root.FLAG_SUPPORTS_IS_CHILD),
            Root.COLUMN_MIME_TYPES to "*/*",
            Root.COLUMN_AVAILABLE_BYTES to baseDir.usableSpace
        )
        cursor.addRow(cols.map { values[it] })
        return cursor
    }

    // ---------------- documents ----------------

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val cols = projection ?: DEFAULT_DOCUMENT_PROJECTION
        val cursor = MatrixCursor(cols)
        val f = fileForDocId(documentId)
        // 不存在必须抛 FileNotFoundException，否则调用方（文件管理器）会拿到 size=0 的
        // 假行，误判"文件已存在"并弹冲突对话框
        if (!f.exists()) throw FileNotFoundException("文档不存在：$documentId")
        cursor.addRow(buildRow(cols, documentId, f))
        return cursor
    }

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        android.util.Log.i(
            "SmbDocsProvider",
            "queryChild parent=$parentDocumentId callerUid=${android.os.Binder.getCallingUid()}"
        )
        val cols = projection ?: DEFAULT_DOCUMENT_PROJECTION
        val cursor = MatrixCursor(cols)
        val parent = fileForDocId(parentDocumentId)
        if (!parent.exists() || !parent.isDirectory) {
            throw FileNotFoundException("目录不存在：$parentDocumentId")
        }
        val children = parent.listFiles() ?: return cursor
        for (child in children.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })) {
            cursor.addRow(buildRow(cols, docIdOf(child), child))
        }
        return cursor
    }

    override fun querySearchDocuments(
        rootId: String,
        query: String,
        projection: Array<out String>?
    ): Cursor {
        return MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
    }

    override fun getDocumentType(documentId: String): String {
        val f = fileForDocId(documentId)
        if (!f.exists()) throw FileNotFoundException("文档不存在：$documentId")
        return if (f.isDirectory) Document.MIME_TYPE_DIR else guessMime(f)
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean {
        return runCatching {
            val base = fileForDocId(parentDocumentId)
            val child = fileForDocId(documentId)
            child.path.startsWith(base.path + File.separator) || child == base
        }.getOrDefault(false)
    }

    // ---------------- 内容读写 ----------------

    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?
    ): ParcelFileDescriptor {
        val f = fileForDocId(documentId)
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode(mode))
    }

    override fun createDocument(
        parentDocumentId: String,
        mimeType: String,
        displayName: String
    ): String {
        val parent = fileForDocId(parentDocumentId)
        val target = File(parent, displayName)
        val ok = if (mimeType == Document.MIME_TYPE_DIR) {
            target.mkdirs()
        } else {
            target.parentFile?.mkdirs()
            target.createNewFile()
        }
        if (!ok) throw FileNotFoundException("无法创建：${target.absolutePath}")
        // 应用私有目录 umask 0077，默认会建成 0600/0700，SMB 会话与第三方写入会因权限被拒。
        // 统一放开为 0666（文件）/ 0777（目录），与 SMB 侧创建的文件保持一致。
        if (mimeType == Document.MIME_TYPE_DIR) {
            target.setReadable(true, false)
            target.setWritable(true, false)
            target.setExecutable(true, false)
        } else {
            target.setReadable(true, false)
            target.setWritable(true, false)
        }
        return docIdOf(target)
    }

    override fun deleteDocument(documentId: String) {
        val f = fileForDocId(documentId)
        if (!f.deleteRecursively()) throw FileNotFoundException("无法删除：${f.absolutePath}")
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        val f = fileForDocId(documentId)
        val target = File(f.parentFile, displayName)
        if (!f.renameTo(target)) throw FileNotFoundException("无法重命名：${f.absolutePath}")
        return docIdOf(target)
    }

    // ---------------- helpers ----------------

    /** documentId = 绝对路径（模板 provider 同款，界面层兼容性最好）。 */
    private fun docIdOf(f: File): String = f.canonicalFile.absolutePath

    private fun fileForDocId(documentId: String): File {
        val f = if (documentId.isEmpty()) baseDir else File(documentId).canonicalFile
        if (f != baseDir && !f.path.startsWith(baseDir.path + File.separator)) {
            throw FileNotFoundException("路径越界：$documentId")
        }
        return f
    }

    private fun guessMime(f: File): String {
        val ext = f.extension.lowercase()
        return android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
    }

    private fun buildRow(cols: Array<out String>, documentId: String, file: File): Array<Any?> {
        val dir = file.isDirectory
        val isRoot = file.canonicalFile == baseDir
        return cols.map { col ->
            when (col) {
                Document.COLUMN_DOCUMENT_ID -> documentId
                Document.COLUMN_DISPLAY_NAME -> if (isRoot) "DroidSMB" else file.name
                Document.COLUMN_SUMMARY -> null
                Document.COLUMN_MIME_TYPE -> if (dir) Document.MIME_TYPE_DIR else guessMime(file)
                Document.COLUMN_LAST_MODIFIED -> file.lastModified()
                Document.COLUMN_SIZE -> if (dir) null else file.length()
                Document.COLUMN_FLAGS -> {
                    var flags = 0
                    if (file.canWrite()) {
                        flags = flags or Document.FLAG_SUPPORTS_WRITE or
                            Document.FLAG_SUPPORTS_DELETE or
                            Document.FLAG_SUPPORTS_RENAME
                    }
                    if (dir) flags = flags or Document.FLAG_DIR_PREFERS_GRID
                    flags
                }
                else -> null
            }
        }.toTypedArray()
    }
}
