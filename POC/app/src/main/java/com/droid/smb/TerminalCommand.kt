// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

/** One line of shell input, never an instruction to execute on selection. */
internal data class TerminalCommand(val label: String, val line: String) {
    fun error(): String? = when {
        label.isBlank() || label.length > 20 -> "名称须为 1–20 个字符"
        line.isBlank() || line.length > 512 -> "命令须为 1–512 个字符"
        !isSingleCommand(label) || !isSingleCommand(line) -> "请使用单行文本，不能含换行或控制符"
        else -> null
    }

    companion object {
        const val LIMIT = 12
        val defaults = listOf(
            TerminalCommand("查看当前目录", "pwd && ls -lah"),
            TerminalCommand("进入应用共享目录", "cd /mnt/share && ls -lah"),
            TerminalCommand("查看磁盘空间", "df -h / /mnt/share"),
            TerminalCommand("查看 Debian 版本", "cat /etc/os-release"),
            TerminalCommand("查看 Samba 版本", "smbd --version"),
            TerminalCommand("刷新软件包索引", "apt update")
        )

        // Tabs and newlines are excluded by validation. Shell quoting and spaces
        // round-trip literally. An intentionally empty menu is not a first run.
        fun encode(items: List<TerminalCommand>): String {
            require(items.size <= LIMIT && items.all { it.error() == null })
            return items.joinToString("\n") { "${it.label}\t${it.line}" }
        }

        fun decode(value: String?): List<TerminalCommand> {
            if (value == null) return defaults
            return value.splitToSequence('\n').mapNotNull { row ->
                if ('\t' !in row) return@mapNotNull null
                TerminalCommand(row.substringBefore('\t'), row.substringAfter('\t')).takeIf { it.error() == null }
            }.take(LIMIT).toList()
        }
    }
}

internal fun isSingleCommand(text: String) = text.none { it.isISOControl() || it == '\u2028' || it == '\u2029' }
