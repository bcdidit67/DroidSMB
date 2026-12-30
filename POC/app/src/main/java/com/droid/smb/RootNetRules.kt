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

import java.util.concurrent.TimeUnit

/**
 * root 模式 445 → 4450 iptables 重定向规则管理。
 *
 * 生产架构（第二十三轮真机验证定案）：smbd 永远以 App 身份运行（端口 4450），
 * root 只负责挂/摘规则，不托管任何服务进程。
 *
 * 要点：
 * - 必须 `-I 1` 插链顶：MIUI 厂商链（wmsctrl/onelink 等）会先吞掉 `-A` 追加的流量
 * - 插入幂等：先清同名旧规则再插，避免重复累积
 * - 移除返回实际移除条数（RULES_REMOVED:n），UI 提示「已移除 n 条」或「本就不存在」
 * - 规则为 RAM 态，设备重启即失效；启动服务时自动重挂
 * - 读流放独立线程 + waitFor 超时（防 su 授权弹窗等待时卡死调用线程）
 *
 * 注意：移除只影响「新连接」，Windows 已建立的 SMB 会话不会断开，
 * 资源管理器刷新仍可能看到列表 —— 需断开重连（net use /delete 或重启资源管理器）才直观。
 */
object RootNetRules {
    private const val ADD_PREROUTING = "-t nat -I PREROUTING 1 -p tcp --dport 445 -j REDIRECT --to-ports 4450"
    private const val ADD_OUTPUT = "-t nat -I OUTPUT 1 -p tcp --dport 445 -j REDIRECT --to-ports 4450"
    private const val DEL_PREROUTING = "-t nat -D PREROUTING -p tcp --dport 445 -j REDIRECT --to-ports 4450"
    private const val DEL_OUTPUT = "-t nat -D OUTPUT -p tcp --dport 445 -j REDIRECT --to-ports 4450"

    data class Result(val ok: Boolean, val detail: String, val count: Int = 0)

    /** 幂等插入：清掉全部同名旧规则后插到链顶。 */
    fun addRules(): Result {
        val r = su(
            "while iptables $DEL_PREROUTING 2>/dev/null; do :; done; " +
                "while iptables $DEL_OUTPUT 2>/dev/null; do :; done; " +
                "iptables $ADD_PREROUTING && iptables $ADD_OUTPUT && echo RULES_ADDED"
        )
        return r.copy(count = if (r.ok) 2 else 0)
    }

    /** 摘除全部同名规则，返回实际移除条数（PREROUTING + OUTPUT 合计）。 */
    fun removeRules(): Result {
        val r = su(
            "n=0; " +
                "while iptables $DEL_PREROUTING 2>/dev/null; do n=\$((n+1)); done; " +
                "while iptables $DEL_OUTPUT 2>/dev/null; do n=\$((n+1)); done; " +
                "echo RULES_REMOVED:\$n"
        )
        val n = Regex("RULES_REMOVED:(\\d+)").find(r.detail)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return r.copy(count = n)
    }

    /** 规则是否在位（PREROUTING 链存在 445→4450 REDIRECT 即视为启用）。 */
    fun isPresent(): Boolean {
        val r = su("iptables -t nat -S PREROUTING 2>/dev/null | grep -w 445")
        return r.ok && r.detail.contains("REDIRECT")
    }

    private fun su(cmd: String, timeoutSec: Long = 10): Result {
        val p = try {
            ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
        } catch (e: Exception) {
            return Result(false, "无法启动 su：${e.message}")
        }
        var out = ""
        val t = Thread { runCatching { out = p.inputStream.bufferedReader().readText() } }
        t.start()
        if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) {
            p.destroyForcibly(); t.join(1500)
            return Result(false, "su 执行超时（可能正在等待 root 授权弹窗）")
        }
        t.join(1500)
        val code = p.exitValue()
        return if (code == 0) Result(true, out.trim())
        else Result(false, "退出码 $code：${out.trim().take(160).ifBlank { "（无输出）" }}")
    }
}