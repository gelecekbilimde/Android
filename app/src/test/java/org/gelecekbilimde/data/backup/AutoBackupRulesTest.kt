package org.gelecekbilimde.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Android'in otomatik yedeklemesi: ayarlar, model ve Kaydedilenler yedeklenir; PDF ve iç durum yedeklenmez. */
class AutoBackupRulesTest {

    private fun includes(file: String): List<String> {
        val text = File("src/main/res/xml/$file").readText()
        return Regex("<include domain=\"(\\w+)\" path=\"([^\"]+)\"").findAll(text).map { "${it.groupValues[1]}:${it.groupValues[2]}" }.toList()
    }

    private val expected = listOf(
        "sharedpref:feed.xml", "sharedpref:arxiv.xml", "sharedpref:dergipark.xml", "sharedpref:gorunum.xml",
        "sharedpref:okuma_ayarlari.xml", "sharedpref:notification_preferences.xml",
        "file:interest_model.json", "database:local_database"
    )

    @Test
    fun settings_model_and_bookmarks_are_backed_up() {
        val legacy = includes("backup_rules.xml")
        expected.forEach { assertTrue("backup_rules.xml: $it yok", it in legacy) }
        // Android 12+: bulut yedeği ve telefondan telefona aktarım aynı listeyi kullanır.
        val modern = includes("data_extraction_rules.xml")
        assertEquals(legacy.size * 2, modern.size)
        assertEquals(legacy.toSet(), modern.toSet())
    }

    @Test
    fun downloads_crash_log_and_internal_state_are_not_backed_up() {
        val all = includes("backup_rules.xml") + includes("data_extraction_rules.xml")
        assertFalse(all.any { it.contains("papers") || it.contains("hata-gunlugu") || it.contains("androidx.work") || it.contains("com.google") })
    }
}
