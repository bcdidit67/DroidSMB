// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

import com.droid.smb.EngineController.Preflight
import com.droid.smb.PocViewModel.Oobe
import org.junit.Assert.*
import org.junit.Test

class SetupFlowTest {
    @Test fun resumesExistingDebianAndDetectsSambaWithoutConfirmation() {
        val vm = PocViewModel()
        vm.applyRootfsState(false, false, Preflight.NO_SAMBA)
        vm.startOobe()
        assertEquals(Oobe.INSTALL_SAMBA, vm.oobe)
        vm.openSambaTerminal()
        assertEquals(Oobe.IDLE, vm.oobe)
        assertEquals(2, vm.consumePendingTab())
        vm.applyRootfsState(false, false, Preflight.NO_SAMBA)
        assertEquals(Oobe.IDLE, vm.oobe)
        vm.applyRootfsState(false, false, Preflight.OK)
        assertEquals(Oobe.DONE, vm.oobe)
        assertNull(vm.terminalPrefill)
        vm.finishOobe()
        assertEquals(0, vm.consumePendingTab())
        vm.startOobe()
        assertEquals(Oobe.DONE, vm.oobe)
    }

    @Test fun adjacentPageCannotConsumeOrExecutePrefillAndDraftSurvivesReentry() {
        val vm = PocViewModel()
        vm.openSambaTerminal()
        vm.consumeTerminalPrefill(active = false)
        assertEquals("", vm.terminalInput)
        assertNotNull(vm.terminalPrefill)
        vm.consumeTerminalPrefill(active = true)
        assertEquals("apt update && apt install -y samba && echo SMB_INSTALL_DONE", vm.terminalInput)
        assertNull(vm.terminalPrefill)
        vm.terminalInput = "draft"
        vm.consumeTerminalPrefill(active = true)
        assertEquals("draft", vm.terminalInput)
    }

    @Test fun interruptedDpkgOnlyPrefillsRecoveryAndNeverResetsRootfs() {
        val vm = PocViewModel()
        vm.applyRootfsState(false, false, Preflight.NO_SAMBA, pending = true)
        vm.startOobe()
        assertEquals(Oobe.INSTALL_SAMBA, vm.oobe)
        vm.openSambaTerminal()
        assertTrue(vm.terminalInput.isEmpty())
        vm.consumeTerminalPrefill(active = true)
        assertEquals("dpkg --configure -a && apt update && apt install -y samba && echo SMB_INSTALL_DONE", vm.terminalInput)
        vm.applyRootfsState(false, false, Preflight.NO_SAMBA, pending = false)
        assertFalse(vm.sambaInstallCommand.startsWith("dpkg"))
        assertTrue(vm.terminalInput.startsWith("dpkg"))
        vm.applyRootfsState(false, false, Preflight.OK)
        assertEquals(Oobe.DONE, vm.oobe)
        assertEquals("", vm.terminalInput)
    }

    @Test fun onlyMissingNonLegacyRootfsOpensDownload() {
        val vm = PocViewModel()
        vm.applyRootfsState(true, true, Preflight.NO_ROOTFS)
        vm.startOobe()
        assertEquals(Oobe.IDLE, vm.oobe)
        vm.applyRootfsState(false, false, Preflight.NO_ROOTFS)
        vm.startOobe()
        assertEquals(Oobe.DOWNLOAD, vm.oobe)
    }
}
