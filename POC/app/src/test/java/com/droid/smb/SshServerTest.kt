// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Base64
import java.util.concurrent.TimeUnit

class SshServerTest {
    @get:Rule val folder = TemporaryFolder()
    // Synthetic wire-format fixture, not a login credential.
    private val blob = "\u0000\u0000\u0000\u000bssh-ed25519\u0000\u0000\u0000 ".toByteArray() + ByteArray(32) { it.toByte() }
    private val key = "ssh-ed25519 ${Base64.getEncoder().encodeToString(blob)}"
    private val ip = "192.168.99.123"

    @Test fun acceptsOnlyOnePublicKeyAndDropsComments() {
        assertEquals(key, SshConfig.publicKey(" $key workstation\n"))
        val bad = blob.clone().also { it[3] = 1 }
        listOf("", "private", "ssh-rsa invalid", "command=foo $key", "$key\n$key", "$key pc\r$key", key.dropLast(1),
            "ssh-ed25519 ${Base64.getEncoder().encodeToString(bad)}").forEach { assertNull(SshConfig.publicKey(it)) }
    }

    @Test fun neverListensOnWildcardPublicOrReservedEndpoint() {
        for (address in listOf("0.0.0.0", "::", "127.0.0.1", "192.0.2.1", "172.32.1.2", "10.0.1.999", "$ip;id", "10.1.1.1\n")) {
            assertThrows(IllegalArgumentException::class.java) { SshConfig.script(address, 2222) }
        }
        assertTrue(SshConfig.validAddress("10.0.0.8"))
        assertTrue(SshConfig.validAddress("172.31.0.8"))
        for (port in listOf(0, 22, 1023, 4450, 65536)) assertFalse(SshConfig.validPort(port))
        val args = SshConfig.options(ip, 2222)
        assertTrue(args.containsAll(listOf("ListenAddress=$ip", "PasswordAuthentication=no", "KbdInteractiveAuthentication=no",
            "AuthenticationMethods=publickey", "DisableForwarding=yes", "PermitRootLogin=prohibit-password", "AllowUsers=root")))
        assertFalse(SshConfig.script(ip, 2222).contains(key))
    }

    @Test fun installingSshOnlyStagesTheCommandAndIsNotSambaSetup() {
        val vm = PocViewModel()
        assertFalse(vm.sshStatus.busy)
        vm.applyRootfsState(false, true, EngineController.Preflight.NO_SAMBA)
        vm.openTerminal(SshConfig.INSTALL)
        assertEquals("", vm.terminalInput)
        vm.consumeTerminalPrefill(true)
        assertEquals(SshConfig.INSTALL, vm.terminalInput)
        vm.applyRootfsState(false, true, EngineController.Preflight.OK)
        assertEquals(PocViewModel.Oobe.IDLE, vm.oobe)
        assertFalse(vm.sshStatus.busy)
    }

    @Test fun bashParsesBothScriptsAndEofStopsTheSupervisedChild() {
        assumeTrue(File("/bin/bash").canExecute())
        for (text in listOf(SshConfig.INSTALL, SshConfig.script(ip, 2222))) {
            assertEquals(0, ProcessBuilder("/bin/bash", "-n", "-c", text).start().waitFor())
        }
        // No network listener: stand in for the foreground child with a local process.
        val p = ProcessBuilder("/bin/bash", "-c", "set -eu; sleep 15 </dev/null &\n" + SshConfig.SUPERVISE + "\nwait || true").start()
        assertFalse(p.waitFor(150, TimeUnit.MILLISECONDS))
        p.outputStream.close()
        assertTrue(p.waitFor(3, TimeUnit.SECONDS))
        assertEquals(0, p.exitValue())
    }

    @Test fun isolatedHostKeySetupReusesFingerprintAndCleansUpAuthorization() {
        assumeTrue(File("/bin/bash").canExecute() && File("/usr/bin/ssh-keygen").canExecute())
        // Use an isolated, JUnit-owned working directory and only the pre-listen part of the script.
        val setup = SshConfig.script(ip, 2222).substringBefore("/usr/sbin/sshd -D")
            .replace("/root/.droidsmb-ssh", "./session").replace("/run/sshd", "./run")
        assertFalse(setup.contains("/root/") || setup.contains("/run/sshd") || setup.contains("/usr/sbin/sshd"))
        assertTrue(setup.contains("trap 'rm -f -- ./session/client.pub' EXIT"))
        fun prepare(): String {
            val process = ProcessBuilder("/bin/bash", "-c", setup).directory(folder.root).start()
            process.outputStream.bufferedWriter().use { it.write("$key\n") }
            assertTrue(process.waitFor(5, TimeUnit.SECONDS))
            assertEquals(0, process.exitValue())
            assertFalse(File(folder.root, "session/client.pub").exists())
            return process.inputStream.bufferedReader().use { it.readText() }
        }
        val first = prepare()
        assertTrue(first.startsWith("DROIDSMB_HOST SHA256:"))
        assertTrue(first == prepare())
    }

    @Test fun cancellationBeforeSpawnDoesNotSendAKey() = runBlocking {
        assumeTrue(File("/bin/bash").canExecute())
        val server = SshServer()
        val received = File(folder.root, "received")
        server.start(this, ip, 2222, key) {
            server.stop()
            ProcessBuilder("/bin/bash", "-c", "if read -r line; then touch received; fi").directory(folder.root).start()
        }
        withTimeout(3000) { while (server.status.busy) delay(10) }
        assertFalse(received.exists())
    }

    @Test fun daemonNeedsListeningSignalAndStopsOnRequest() = runBlocking {
        assumeTrue(File("/bin/bash").canExecute())
        val server = SshServer()
        server.start(this, ip, 2222, key) {
            ProcessBuilder("/bin/bash", "-c", "read -r k; echo 'DROIDSMB_HOST SHA256:fixture'; " +
                "echo 'Server listening on $ip port 2222.'; read -r -t 5 _").start()
        }
        try {
            withTimeout(3000) { while (server.status.phase != SshPhase.LISTENING) delay(10) }
            assertEquals("ssh -p 2222 root@$ip", server.status.connection)
            assertEquals("SHA256:fixture", server.status.fingerprint)
            server.start(this, ip, 2222, key) { error("duplicate start") }
        } finally { server.stop() }
        withTimeout(3000) { while (server.status.busy) delay(10) }
        assertEquals("", server.status.connection)
    }

    @Test fun failedBindNeverReportsSuccess() = runBlocking {
        assumeTrue(File("/bin/bash").canExecute())
        val server = SshServer()
        server.start(this, ip, 2222, key) {
            ProcessBuilder("/bin/bash", "-c", "read -r k; echo 'Address already in use'; exit 1").start()
        }
        withTimeout(3000) { while (server.status.busy) delay(10) }
        assertTrue(server.status.summary.contains("占用"))
    }

    @Test fun localOpenSshParsesTheActualPolicyWithoutOpeningAPort() {
        val binary = "/usr/sbin/sshd"
        assumeTrue(File(binary).canExecute())
        val p = ProcessBuilder(listOf(binary, "-G") + SshConfig.options(ip, 2222)).redirectErrorStream(true).start()
        val output = p.inputStream.bufferedReader().use { it.readText() }
        assumeTrue(!output.contains("unknown option") && !output.contains("illegal option"))
        assertEquals(0, p.waitFor())
        val fields = output.lines()
        assertEquals(listOf("listenaddress $ip:2222"), fields.filter { it.startsWith("listenaddress ") })
        assertTrue(fields.containsAll(listOf("authenticationmethods publickey", "passwordauthentication no",
            "kbdinteractiveauthentication no", "disableforwarding yes", "authorizedkeysfile ${SshConfig.AUTHORIZED}")))
    }
}
