package org.gelecekbilimde.data.crash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogTest {

    private val header = CrashLog.Header(time = "2026-12-01 20:00", appVersion = "3.3.0 (27)", android = "14 (API 34)", device = "Pixel 8")

    @Test
    fun entry_contains_header_and_stack_trace_but_no_message_text() {
        val error = IllegalStateException("kullanıcı: ayse@example.com")
        val entry = CrashLog.entry(header, error)
        assertTrue(entry.contains("3.3.0 (27)"))
        assertTrue(entry.contains("Pixel 8"))
        assertTrue(entry.contains("java.lang.IllegalStateException"))
        assertTrue(entry.contains("CrashLogTest"))
        // Hata mesajında kişisel bilgi olabilir; yalnızca türü ve yığın izi yazılır.
        assertFalse(entry.contains("ayse@example.com"))
    }

    @Test
    fun entry_includes_causes_without_messages() {
        val error = RuntimeException("dış", java.io.IOException("iç: gizli"))
        val entry = CrashLog.entry(header, error)
        assertTrue(entry.contains("Caused by: java.io.IOException"))
        assertFalse(entry.contains("gizli"))
    }

    @Test
    fun append_keeps_only_the_latest_entries() {
        var log = ""
        for (i in 1..7) log = CrashLog.append(log, "kayıt $i", max = 5)
        val entries = CrashLog.entries(log)
        assertEquals(5, entries.size)
        assertEquals("kayıt 7", entries.first())
        assertEquals("kayıt 3", entries.last())
    }

    @Test
    fun entries_of_empty_log_is_empty() {
        assertTrue(CrashLog.entries("").isEmpty())
    }
}
