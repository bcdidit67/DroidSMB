// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

class EngineControllerTest {
    private class TrackingOutputStream : ByteArrayOutputStream() {
        var flushCount = 0
        var closed = false

        override fun flush() {
            flushCount++
            super.flush()
        }

        override fun close() {
            closed = true
            super.close()
        }
    }

    @Test fun passwordInputIsFlushedButTheInheritedStdinStaysOpen() {
        val output = TrackingOutputStream()
        val writer = output.bufferedWriter()

        writeSmbPasswordAndKeepOpen(writer, "test-password")

        assertEquals("test-password\ntest-password\n", output.toString(Charsets.UTF_8.name()))
        assertTrue(output.flushCount > 0)
        assertFalse(output.closed)

        writer.close()
        assertTrue(output.closed)
    }
}
