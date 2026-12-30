// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SmbIdentityTest {
    @get:Rule val folder = TemporaryFolder()
    private val root get() = folder.root
    private val source = "[global]\n   security = user\n[poc]\n path = /mnt/share\n valid users = pocuser\n"
    private val passwd = "root:x:0:0:root:/root:/bin/bash\npocuser:x:1000:1000:pocuser:/nonexistent:/usr/sbin/nologin\n"
    private fun file(path: String, body: String) = File(root, path).apply { parentFile!!.mkdirs(); writeText(body) }

    @Test fun renameOnlyOverlaysManagedFilesForSmbAndCanRevert() {
        val stock = file("etc/samba/smb.conf", "[global]\n[homes]\n")
        val custom = file("etc/samba/droidsmb.conf", source)
        val original = file("etc/passwd", passwd)
        val setup = SmbIdentity(root)
        val runtime = folder.newFolder("runtime")
        assertEquals(custom, setup.configFile())
        setup.checkChange("my_files-1")
        val mounts = setup.mounts("my_files-1", setup.configFile(), runtime)
        assertTrue(mounts.contains("$runtime/passwd:/etc/passwd"))
        assertTrue(mounts.contains("$runtime/smb.conf:/etc/samba/droidsmb.conf"))
        val config = File(runtime, "smb.conf").readText()
        assertTrue(config.contains("valid users = my_files-1"))
        assertTrue(config.contains("droidsmb-my_files-1.tdb"))
        assertFalse(config.contains("pocuser"))
        assertEquals(passwd.replace("pocuser", "my_files-1"), File(runtime, "passwd").readText())
        setup.checkChange("pocuser")
        assertTrue(setup.mounts("pocuser", custom, runtime).isEmpty())
        assertEquals("[global]\n[homes]\n", stock.readText())
        assertEquals(source, custom.readText())
        assertEquals(passwd, original.readText())
    }

    @Test fun preexistingPocShareAndOtherSectionsArePreserved() {
        val other = "[other]\nvalid users = pocuser\n"
        val stock = file("etc/samba/smb.conf", source + other)
        assertEquals(stock, SmbIdentity(root).configFile())
        val overlay = SmbIdentity.configFor(stock.readText(), "alice")
        assertTrue(overlay.contains(other))
        assertTrue(overlay.contains("path = /mnt/share"))
        assertTrue(overlay.contains("valid users = alice"))
    }

    @Test fun refusesSystemCollisionsAmbiguousPoliciesAndShellMetacharacters() {
        for (name in listOf("-f", "root", "guest", "a:b", "a;id", "a b", "a\nb", "a'", "a".repeat(32))) {
            assertThrows(IllegalArgumentException::class.java) { SmbIdentity.configFor(source, name) }
        }
        for (other in listOf("alice:x:42:42::/:/bin/sh", "another:x:1000:1000::/:/bin/sh")) {
            assertThrows(IllegalArgumentException::class.java) { SmbIdentity.passwdFor(passwd + other, "alice") }
        }
        for (config in listOf("[poc]", source.replace("pocuser", "bob"), source + "valid users = bob")) {
            assertThrows(IllegalArgumentException::class.java) { SmbIdentity.configFor(config, "alice") }
        }
    }

    @Test fun passwordNeverAddsAnExtraPromptOrAppearsInCredentialDescription() {
        val generated = ShareAccount.randomPassword()
        assertEquals(20, generated.length)
        assertNull(ShareAccount.passwordError(generated, generated))
        assertFalse(ShareAccount.Credentials("alice", generated).toString().contains(generated))
        assertNotNull(ShareAccount.passwordError(generated, ""))
        for (value in listOf("short", " ".repeat(8), "x".repeat(65), "$generated\n", "$generated\r", "$generated\u0000")) {
            assertNotNull(ShareAccount.passwordError(value, value))
        }
    }
}
