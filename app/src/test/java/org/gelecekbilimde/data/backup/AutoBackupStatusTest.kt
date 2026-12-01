package org.gelecekbilimde.data.backup

import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupStatusTest {

    @Test
    fun shows_folder_and_first_backup_pending() {
        val text = AutoBackup.status("Documents", last = 0L, failed = false, now = 1_000_000L)
        assertTrue(text.startsWith("Klasör: Documents · ilk yedek hazırlanıyor"))
    }

    @Test
    fun shows_just_now_after_a_fresh_backup() {
        assertTrue(AutoBackup.status("Belgeler", last = 1_000_000L, failed = false, now = 1_030_000L).contains("son yedek: az önce"))
    }

    @Test
    fun asks_to_pick_folder_again_after_a_failure() {
        assertTrue(AutoBackup.status(null, last = 5L, failed = true).contains("klasörü yeniden seç"))
    }
}
