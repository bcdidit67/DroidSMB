// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

import android.content.Context
import java.security.SecureRandom
import java.util.Base64

/** Per-install credential. Never include this in argv, logs or the shared directory. */
internal object ShareAccount {
    const val DEFAULT_USER = "pocuser"
    private val namePattern = Regex("[a-z][a-z0-9_-]{0,30}")
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("share_account", Context.MODE_PRIVATE)

    // Not a data class: never include secrets in a generated toString().
    class Credentials(val user: String, val password: String)

    fun validName(name: String) = namePattern.matches(name) &&
        name !in setOf("root", "nobody", "guest", "administrator", "sshd")

    fun passwordError(password: String, repeat: String): String? = when {
        password.length !in 8..64 || password.isBlank() || !isSingleCommand(password) -> "密码须为 8–64 个字符，不含控制符"
        password != repeat -> "两次输入的密码不同"
        else -> null
    }

    fun randomPassword(): String = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(ByteArray(15).also { SecureRandom().nextBytes(it) })

    fun username(ctx: Context) = prefs(ctx).getString("username", null) ?: DEFAULT_USER

    @Synchronized
    fun load(ctx: Context): Credentials {
        val store = prefs(ctx)
        val password = store.getString("password", null) ?: randomPassword().also {
            store.edit().putString("password", it).apply()
        }
        return Credentials(username(ctx), password)
    }

    @Synchronized
    fun save(ctx: Context, user: String, newPassword: String?) {
        require(validName(user))
        val password = newPassword ?: load(ctx).password
        require(passwordError(password, password) == null)
        prefs(ctx).edit().putString("username", user).putString("password", password).apply()
    }
}
