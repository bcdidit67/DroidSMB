/*
 * DroidSMB - SMB server for Android
 * Copyright (C) 2026  DroidSMB contributors
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package com.droid.smb

import com.droid.smb.LogHub.Module
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LogHubTest {
    @get:Rule val logs = TemporaryFolder()
    private val day = "2026-12-27"

    private fun file(module: Module) = File(logs.root, "[${module.tag}]$day.log")

    @Test fun readsInitializationBeforeSmbStartsAndCombinesFilters() {
        file(Module.APP).writeText("[APP][INFO] $day 09:00:00.001 | APP_START\n")
        file(Module.PROOT).writeText(
            "[PROOT][WARN] $day 09:00:01.001 | DNS_FAIL | 解析失败 | timeout\n" +
                "[PROOT][INFO] $day 09:00:01.001 | DNS_OK\n"
        )
        file(Module.UI).writeText("[UI][ERROR] $day 09:00:02.234 | SHARE_FAIL\n")
        val records = LogHub.Reader(logs.root).read(day).records
        assertEquals(listOf("SHARE_FAIL", "DNS_OK", "DNS_FAIL", "APP_START"), records.map { it.event })
        assertEquals("09:00:02.234", records.first().time)
        assertEquals(2, records.count { it.matches(null, "", true) })
        val warning = records.single { it.matches(Module.PROOT, "dns", true) }
        assertTrue(warning.matches(null, "TIMEOUT", false))
        assertTrue(warning.matches(null, "解析", false))
        assertFalse(warning.matches(Module.SMB, "dns", false))
    }

    @Test fun ignoresLegacyCommandContinuationsAndIncompleteLines() {
        val log = file(Module.PROOT)
        log.writeText(
            "================ SESSION START 08:00:00 ================\n" +
                "[PROOT][INFO] $day 08:00:01.000 | LAUNCH_CMD | private-marker\n" +
                "private-continuation\n[not a record] private-marker\n" +
                "[UI][INFO] $day 08:00:02.000 | WRONG_MODULE | private-marker\n" +
                "[PROOT][INFO] $day 08:00:03.000 | READY"
        )
        val reader = LogHub.Reader(logs.root)
        val command = reader.read(day).records.single()
        assertEquals("LAUNCH_CMD", command.event)
        assertFalse(command.matches(null, "private", false))
        log.appendText("\n")
        assertEquals("READY", reader.read(day).records.first().event)
        assertTrue(log.readText().contains("private-marker"))
    }

    @Test fun boundedTailSkipsPartialUtf8AndUnlabelledScriptFragments() {
        file(Module.PROOT).writeText(
            "[PROOT][INFO] $day 07:00:00.000 | OUTSIDE_WINDOW\n" +
                "[PROOT][INFO] $day 08:00:00.000 | LAUNCH_CMD | ${"例".repeat(30_000)}\n" +
                "private-continuation\n[PROOT][INFO] $day 09:00:00.000 | READY | 就绪\n"
        )
        assertEquals("就绪", LogHub.Reader(logs.root).read(day).records.single().detail)
    }

    @Test fun limitsPerModuleAndReusesStableRecordsUntilDayChanges() {
        file(Module.SMB).writeText(buildString {
            for (i in 0..LogHub.MAX_RECORDS) append("[SMB][INFO] $day 09:00:00.000 | OUT | $i\n")
        })
        val reader = LogHub.Reader(logs.root)
        val first = reader.read(day).records
        assertEquals(LogHub.MAX_RECORDS, first.size)
        assertEquals("1", first.last().detail)
        assertEquals(first.size, first.distinctBy { it.offset }.size)
        file(Module.APP).writeText("[APP][INFO] $day 09:00:01.000 | APP_START\n")
        assertSame(first.last(), reader.read(day).records.last())
        assertTrue(reader.read("2026-12-28").records.isEmpty())
    }
}
