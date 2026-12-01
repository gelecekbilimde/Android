package org.gelecekbilimde.data.crash

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Gizlilik dostu hata günlüğü: uygulama çökünce hatanın türü ve yığın izi yalnızca cihazda saklanır.
 * Hiçbir şey kendiliğinden gönderilmez; kullanıcı Ayarlar > Hata günlüğü'nden görüp isterse paylaşır.
 * Hata mesajları yazılmaz (kişisel bilgi içerebilir); yalnızca hata türleri ve kod satırları.
 */
object CrashLog {

    data class Header(val time: String, val appVersion: String, val android: String, val device: String)

    private const val FILE = "hata-gunlugu.txt"
    private const val SEPARATOR = "\n\n----------\n\n"
    private const val MAX_ENTRIES = 5
    private const val MAX_FRAMES = 40

    private fun file(context: Context) = File(context.filesDir, FILE)

    /** Uygulama açılırken bir kez çağrılır; önceki işleyici (sistem) de çalışmaya devam eder. */
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record(app, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    fun record(context: Context, error: Throwable) {
        val file = file(context)
        val existing = if (file.exists()) file.readText() else ""
        file.writeText(append(existing, entry(header(context), error)))
    }

    fun read(context: Context): List<String> {
        val file = file(context)
        return if (file.exists()) entries(file.readText()) else emptyList()
    }

    fun clear(context: Context) {
        file(context).delete()
    }

    private fun header(context: Context): Header {
        val version = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            @Suppress("DEPRECATION")
            val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
            "${info.versionName} ($code)"
        }.getOrDefault("?")
        return Header(
            time = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()),
            appVersion = version,
            android = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            device = "${Build.MANUFACTURER} ${Build.MODEL}"
        )
    }

    /** Tek bir kayıt: başlık ve mesajsız yığın izi (nedenler dahil). */
    fun entry(header: Header, error: Throwable): String = buildString {
        append("Zaman: ").append(header.time).append('\n')
        append("Uygulama: ").append(header.appVersion).append('\n')
        append("Android: ").append(header.android).append('\n')
        append("Cihaz: ").append(header.device).append('\n')
        append('\n')
        var current: Throwable? = error
        var first = true
        val seen = HashSet<Throwable>()
        while (current != null && seen.add(current)) {
            if (!first) append("Caused by: ")
            append(current.javaClass.name).append('\n')
            current.stackTrace.take(MAX_FRAMES).forEach { append("    at ").append(it.toString()).append('\n') }
            if (current.stackTrace.size > MAX_FRAMES) append("    … ${current.stackTrace.size - MAX_FRAMES} satır daha\n")
            first = false
            current = current.cause
        }
    }.trimEnd()

    /** Yeni kaydı başa ekler, en fazla [max] kayıt tutar. */
    fun append(existing: String, entry: String, max: Int = MAX_ENTRIES): String =
        (listOf(entry) + entries(existing)).take(max).joinToString(SEPARATOR)

    fun entries(log: String): List<String> =
        log.split(SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }
}
