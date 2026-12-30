// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

import java.io.File

/** Temporary PRoot mounts for smbd only. The original Debian files are not migrated in place. */
internal class SmbIdentity(private val root: File) {
    private val stock = File(root, "etc/samba/smb.conf")
    fun configFile(): File = if (stock.isFile && !stock.useLines { lines -> lines.any { it.trim().equals("[poc]", true) } }) {
        File(root, "etc/samba/droidsmb.conf")
    } else stock

    fun checkChange(user: String) {
        require(ShareAccount.validName(user)) { "用户名格式无效或已保留" }
        val passwd = File(root, "etc/passwd")
        if (passwd.isFile) passwdFor(passwd.readText(), user)
        if (user == ShareAccount.DEFAULT_USER) return
        val config = configFile()
        if (config.isFile) configFor(config.readText(), user)
    }

    fun mounts(user: String, config: File, runtime: File): List<String> {
        require(ShareAccount.validName(user))
        if (user == ShareAccount.DEFAULT_USER) return emptyList()
        val passwd = passwdFor(File(root, "etc/passwd").readText(), user)
        val contents = configFor(config.readText(), user)
        runtime.mkdirs()
        val accounts = File(runtime, "passwd").apply { writeText(passwd) }
        val settings = File(runtime, "smb.conf").apply { writeText(contents) }
        return listOf("-b", "$accounts:/etc/passwd", "-b", "$settings:/etc/samba/${config.name}")
    }

    companion object {
        private const val ORIGINAL = "pocuser:x:1000:1000:pocuser:/nonexistent:/usr/sbin/nologin"
        private val validUsers = Regex("""(?i)\s*valid\s+users\s*=\s*pocuser\s*""")
        private val userDirective = Regex("""(?i)\s*valid\s+users\s*=.*""")

        internal fun passwdFor(source: String, user: String): String {
            require(ShareAccount.validName(user))
            val others = source.lineSequence().filter { it != ORIGINAL }.toList()
            require(others.none { it.substringBefore(':').equals(user, true) }) { "此名称已被 Debian 账户占用" }
            require(others.none { it.split(':').getOrNull(2) == "1000" }) { "Debian 中的 UID 1000 已被占用，不能安全改名" }
            return others.joinToString("\n").trimEnd('\n') + "\n$user:x:1000:1000:$user:/nonexistent:/usr/sbin/nologin\n"
        }

        internal fun configFor(source: String, user: String): String {
            require(ShareAccount.validName(user))
            var inShare = false
            var replaced = false
            val conflict = "[poc] 已有自定义用户规则，无法安全改名"
            val result = source.lineSequence().joinToString("\n") { line ->
                if (line.trimStart().startsWith('[')) inShare = line.trim().equals("[poc]", true)
                if (inShare && userDirective.matches(line)) {
                    require(!replaced && validUsers.matches(line)) { conflict }
                    replaced = true
                    "   valid users = $user"
                } else line
            }
            require(replaced) { conflict }
            // Do not expose a previous login or overwrite the user's original passdb.
            return "$result\n[global]\n   passdb backend = tdbsam:/var/lib/samba/private/droidsmb-$user.tdb\n"
        }
    }
}
