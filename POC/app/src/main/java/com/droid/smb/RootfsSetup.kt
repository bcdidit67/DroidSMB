// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes

/** Runs against the extracted tree, not the host's /etc or a running proot. */
internal class RootfsSetup(private val root: File) {
    fun prepare(dns: String, warn: (String, Exception) -> Unit): Boolean {
        var success = true
        fun step(name: String, action: () -> Unit) {
            try {
                action()
            } catch (e: Exception) {
                success = false
                warn(name, e)
            }
        }
        step("DNS") { replace(File(root, "etc/resolv.conf"), "nameserver $dns\n") }
        step("POLICY") { replace(File(root, "usr/sbin/policy-rc.d"), "#!/bin/sh\nexit 101\n", executable = true) }
        step("APT") { configureApt() }
        return success
    }

    // Rename over the directory entry itself: even a dangling systemd link is
    // replaced, never followed. Failed writes leave the old file untouched.
    private fun replace(file: File, contents: String, executable: Boolean = false) {
        val parent = requireNotNull(file.parentFile)
        check(parent.canonicalFile.toPath().startsWith(root.canonicalFile.toPath()))
        parent.mkdirs()
        val tmp = File.createTempFile(".droidsmb-", ".tmp", parent)
        try {
            tmp.writeText(contents)
            check(tmp.setReadable(true, false))
            if (executable) check(tmp.setExecutable(true, false))
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
    }

    private fun configureApt() {
        val list = File(root, "etc/apt/sources.list")
        val deb822 = File(root, "etc/apt/sources.list.d/debian.sources")
        // An empty sources.list.d is normal on Debian 12. Keep options, suites,
        // local repositories and unrelated third-party files exactly as supplied.
        val files = listOf(list, deb822).filter { it.isFile && !Files.isSymbolicLink(it.toPath()) }
        if (files.isEmpty()) {
            val entries = File(root, "etc/apt/sources.list.d").listFiles().orEmpty()
            if (entries.none { it.name.endsWith(".list") || it.name.endsWith(".sources") }) {
                replace(list, "deb $TUNA/debian bookworm main\ndeb $TUNA/debian bookworm-updates main\ndeb $TUNA/debian-security bookworm-security main\n")
            }
            return
        }
        for (file in files) {
            val old = file.readText()
            val updated = old.split('\n').joinToString("\n") { line ->
                if (line.trimStart().startsWith('#')) line else DEBIAN_HOST.replace(line, TUNA)
            }
            if (old != updated) replace(file, updated)
        }
    }

    // dpkg stores numbered journal records until the status database is committed.
    // Neither an empty lock file nor tmp.i alone means that a repair is needed.
    fun hasPendingDpkgUpdates(): Boolean = File(root, "var/lib/dpkg/updates").list()?.any { name ->
        name.isNotEmpty() && name.all { it in '0'..'9' }
    } == true

    /** smbd appears during unpack, well before package configuration finishes. */
    fun sambaInstalled(): Boolean {
        if (!File(root, "usr/sbin/smbd").isFile || !File(root, "usr/bin/smbpasswd").isFile) return false
        val status = File(root, "var/lib/dpkg/status")
        if (!status.exists()) return true // imported non-dpkg tree
        return try {
            status.useLines { lines ->
                var samba = false
                lines.any { line ->
                    if (line.isBlank() || line.startsWith("Package: ")) samba = line == "Package: samba"
                    samba && line.startsWith("Status: ") && line.endsWith(" ok installed")
                }
            }
        } catch (_: IOException) {
            false // dpkg can be replacing its database; retry on the next check
        }
    }

    companion object {
        private const val TUNA = "https://mirrors.tuna.tsinghua.edu.cn"
        private val DEBIAN_HOST = Regex("""https?://(?:deb|security)\.debian\.org(?=/debian(?:-security)?(?:/|\s|$))""")

        /** Unlike File.deleteRecursively, walkFileTree does not follow directory links. */
        fun removeTree(dir: File) {
            Files.walkFileTree(dir.toPath(), object : SimpleFileVisitor<Path>() {
                // proot may leave an empty mode-000 mount point (notably mnt/share).
                override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                    if (exc !is java.nio.file.AccessDeniedException) throw exc
                    Files.delete(file) // fails safely for a non-empty directory
                    return FileVisitResult.CONTINUE
                }

                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    Files.delete(file)
                    return FileVisitResult.CONTINUE
                }

                override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                    if (exc != null) throw exc
                    Files.delete(dir)
                    return FileVisitResult.CONTINUE
                }
            })
        }
    }
}
