// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths

class RootfsSetupTest {
    @get:Rule val folder = TemporaryFolder()
    private val root by lazy { folder.newFolder("rootfs") }
    private val setup by lazy { RootfsSetup(root) }
    private val warnings = mutableListOf<String>()
    private fun file(name: String) = File(root, name).apply { parentFile!!.mkdirs() }
    private fun prepare(dns: String = "192.0.2.1") = setup.prepare(dns) { what, _ -> warnings += what }

    @Test fun fixesV21DanglingLinkAndUsesExistingListDespiteEmptyDropInDirectory() {
        val resolv = file("etc/resolv.conf")
        Files.createSymbolicLink(resolv.toPath(), Paths.get("/run/systemd/resolve/stub-resolv.conf"))
        file("etc/apt/sources.list.d").mkdir()
        val list = file("etc/apt/sources.list")
        list.writeText("deb http://deb.debian.org/debian bookworm main contrib\ndeb http://deb.debian.org/debian-security/ bookworm-security main contrib\n")
        assertTrue(prepare())
        assertFalse(Files.isSymbolicLink(resolv.toPath()))
        assertEquals("nameserver 192.0.2.1\n", resolv.readText())
        val policy = file("usr/sbin/policy-rc.d")
        assertTrue(policy.canExecute())
        assertEquals("#!/bin/sh\nexit 101\n", policy.readText())
        assertFalse(list.readText().contains("deb.debian.org"))
        assertTrue(list.readText().contains("https://mirrors.tuna.tsinghua.edu.cn/debian-security/ bookworm-security main contrib"))
        assertFalse(file("etc/apt/sources.list.d/debian.sources").exists())
        val before = list.readText()
        assertTrue(prepare("192.0.2.2"))
        assertEquals(before, list.readText())
        assertEquals("nameserver 192.0.2.2\n", resolv.readText())
    }

    @Test fun dnsFailureDoesNotBlockPolicyOrDeb822AndLeavesCustomSourcesAlone() {
        file("etc/resolv.conf").mkdir()
        val deb822 = file("etc/apt/sources.list.d/debian.sources")
        deb822.writeText("Types: deb\nURIs: https://deb.debian.org/debian\nSuites: bookworm\nComponents: main\n")
        val other = file("etc/apt/sources.list.d/user.list").apply { writeText("unchanged") }
        assertFalse(prepare())
        assertEquals(listOf("DNS"), warnings)
        assertTrue(file("usr/sbin/policy-rc.d").canExecute())
        assertTrue(deb822.readText().contains("URIs: https://mirrors.tuna.tsinghua.edu.cn/debian\n"))
        assertEquals("unchanged", other.readText())
        assertFalse(file("etc/apt/sources.list").exists())
    }

    @Test fun policyFailureDoesNotBlockApt() {
        file("usr/sbin/policy-rc.d").mkdir()
        assertFalse(prepare())
        assertEquals(listOf("POLICY"), warnings)
        assertTrue(file("etc/apt/sources.list").isFile)
        assertTrue(file("etc/resolv.conf").isFile)
    }

    @Test fun replacementAndResetDoNotFollowExternalLinks() {
        val other = folder.newFolder("other")
        val target = File(other, "file").apply { writeText("unchanged") }
        Files.createSymbolicLink(file("etc/resolv.conf").toPath(), target.toPath())
        Files.createSymbolicLink(file("directory").toPath(), other.toPath())
        assertTrue(prepare())
        RootfsSetup.removeTree(root)
        assertFalse(root.exists())
        assertEquals("unchanged", target.readText())
    }

    @Test fun onlyNumberedDpkgJournalFilesRequireRecovery() {
        assertFalse(setup.hasPendingDpkgUpdates())
        file("var/lib/dpkg/lock").createNewFile()
        file("var/lib/dpkg/updates/tmp.i").createNewFile()
        file("var/lib/dpkg/updates/0002.bak").createNewFile()
        assertFalse(setup.hasPendingDpkgUpdates())
        val update = file("var/lib/dpkg/updates/0000").apply { writeText("Package: example") }
        assertTrue(setup.hasPendingDpkgUpdates())
        assertEquals("Package: example", update.readText())
    }

    @Test fun waitsForDpkgConfigurationAndBothRequiredBinaries() {
        val status = file("var/lib/dpkg/status")
        file("usr/sbin/smbd").createNewFile()
        status.writeText("Package: samba\nStatus: install ok installed\n")
        assertFalse(setup.sambaInstalled())
        file("usr/bin/smbpasswd").createNewFile()
        assertTrue(setup.sambaInstalled())
        status.writeText("Package: samba\nStatus: install ok unpacked\n\nPackage: samba-common\nStatus: install ok installed\n")
        assertFalse(setup.sambaInstalled())
        status.writeText("Package: samba\nStatus: install ok half-configured\n")
        assertFalse(setup.sambaInstalled())
        status.writeText("Package: samba\nStatus: hold ok installed\n")
        assertTrue(setup.sambaInstalled())
    }
}
