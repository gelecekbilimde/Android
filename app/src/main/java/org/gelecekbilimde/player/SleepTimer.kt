package org.gelecekbilimde.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * AntennaPod'daki gibi uyku zamanlayıcısı: süre dolunca oynatıcıyı duraklatır.
 * Uygulama süreci yaşadığı sürece çalışır (oynatma servisi açıkken süreç de açıktır).
 */
object SleepTimer {

    private val handler = Handler(Looper.getMainLooper())
    private var endsAt: Long = 0L
    private var appContext: Context? = null

    private val fire = Runnable {
        endsAt = 0L
        val context = appContext ?: return@Runnable
        var disconnect: (() -> Unit)? = null
        disconnect = PlayerConnection.connect(context) { controller ->
            controller.pause()
            disconnect?.invoke()
        }
    }

    val isActive: Boolean get() = endsAt > SystemClock.elapsedRealtime()

    /** Kalan süre (ms); kapalıysa 0. */
    val remainingMs: Long get() = (endsAt - SystemClock.elapsedRealtime()).coerceAtLeast(0L)

    fun start(context: Context, minutes: Int) {
        appContext = context.applicationContext
        handler.removeCallbacks(fire)
        endsAt = SystemClock.elapsedRealtime() + minutes * 60_000L
        handler.postDelayed(fire, minutes * 60_000L)
    }

    fun cancel() {
        handler.removeCallbacks(fire)
        endsAt = 0L
    }

    val OPTIONS = intArrayOf(5, 15, 30, 45, 60, 90)
}
