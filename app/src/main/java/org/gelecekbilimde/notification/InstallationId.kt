package org.gelecekbilimde.notification

import android.content.Context
import java.util.UUID

/**
 * Bu kurulumun rastgele kimliği (UUID). Bildirim sunucusu, aynı kurulumdan gelen yeni bir uç nokta
 * kaydedildiğinde eskisini siler; böylece yeniden kayıtlar aynı telefona birden çok bildirim götürmez.
 *
 * Kişisel bilgi taşımaz, yalnızca uygulama verisinde durur. Yedeğe girmez (backup_rules /
 * data_extraction_rules listesinde yok): başka bir telefona taşınırsa iki cihaz aynı kimliği paylaşırdı.
 */
object InstallationId {

    private const val PREFS = "kurulum"
    private const val KEY = "kimlik"

    @Synchronized
    fun get(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(KEY, null)?.let { return it }
        val id = UUID.randomUUID().toString()
        prefs.edit().putString(KEY, id).commit()
        return id
    }
}
