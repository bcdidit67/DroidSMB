// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

import org.junit.Assert.*
import org.junit.Test

class TerminalCommandTest {
    @Test fun preservesOrderQuotingAndIntentionallyEmptyMenu() {
        val custom = listOf(TerminalCommand("自定义", "  printf '%s' 'a | b'  "), TerminalCommand("目录", "ls -la"))
        assertEquals(custom, TerminalCommand.decode(TerminalCommand.encode(custom)))
        assertEquals(emptyList<TerminalCommand>(), TerminalCommand.decode(TerminalCommand.encode(emptyList())))
        assertEquals(TerminalCommand.defaults, TerminalCommand.decode(null))
        assertEquals(TerminalCommand.defaults, TerminalCommand.decode(TerminalCommand.encode(TerminalCommand.defaults)))
    }

    @Test fun rejectsControlsOversizedAndMalformedEntries() {
        for (line in listOf("", "  ", "a\rb", "a\nb", "a\u0000b", "a\t", "a\u001bb", "a\u2028b", "x".repeat(513))) {
            assertNotNull(TerminalCommand("name", line).error())
        }
        assertNotNull(TerminalCommand(" ", "pwd").error())
        assertNotNull(TerminalCommand("a\tb", "pwd").error())
        assertEquals(listOf(TerminalCommand("ok", "pwd")), TerminalCommand.decode("bad\na\tb\tc\nok\tpwd"))
        assertEquals(TerminalCommand.LIMIT, TerminalCommand.decode("a\tb\n".repeat(50)).size)
    }

    @Test fun shortcutNeverSilentlyOverwritesDraftOrRunsOnAdjacentPage() {
        val vm = PocViewModel()
        vm.terminalInput = "unsent"
        vm.openTerminal("pwd")
        assertEquals(2, vm.consumePendingTab())
        vm.consumeTerminalPrefill(false, replaceDraft = true)
        vm.consumeTerminalPrefill(true)
        assertEquals("unsent", vm.terminalInput)
        vm.cancelTerminalPrefill()
        assertNull(vm.terminalPrefill)
        vm.openTerminal("bad\nline")
        assertNull(vm.terminalPrefill)
        vm.openTerminal("pwd")
        vm.consumeTerminalPrefill(true, replaceDraft = true)
        assertEquals("pwd", vm.terminalInput)
        assertNull(vm.terminalPrefill)
    }

    @Test fun setupRefreshDoesNotDiscardUnrelatedShortcutOrOpenInstaller() {
        val vm = PocViewModel()
        vm.applyRootfsState(false, true, EngineController.Preflight.NO_SAMBA)
        vm.openSettings(SettingsSection.TERMINAL)
        assertEquals(4, vm.consumePendingTab())
        assertEquals(SettingsSection.TERMINAL, vm.settingsSection)
        vm.openTerminal("pwd")
        assertEquals(SettingsSection.INDEX, vm.settingsSection)
        vm.applyRootfsState(false, true, EngineController.Preflight.OK)
        assertEquals("pwd", vm.terminalPrefill)
        assertEquals(PocViewModel.Oobe.IDLE, vm.oobe)
    }
}
