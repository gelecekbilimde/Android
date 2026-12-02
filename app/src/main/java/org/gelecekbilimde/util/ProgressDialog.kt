package org.gelecekbilimde.util

import android.app.Activity
import android.app.AlertDialog
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.view.LayoutInflater
import android.view.View
import android.widget.RelativeLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import org.gelecekbilimde.R

/**
 *
 * @author ferhatozcelik
 * @since 2023-04-02
 */

class ProgressDialog(var activity: Activity) {
    val builder = AlertDialog.Builder(activity)
    var alertDialog = builder.create()
    var prosses: Boolean = false

    fun createProgressDialog() {
        prosses = false
        val view: View = LayoutInflater.from(activity).inflate(
            R.layout.progress_dialog,
            activity.findViewById<View>(R.id.layoutDialogContainer) as RelativeLayout?
        )
        builder.setView(view)
        alertDialog = builder.create()

        if (alertDialog.window != null) {
            alertDialog.window!!.setBackgroundDrawable(ColorDrawable(0))
        }

    }

    /**
     * Ekran (fragment görünümü) kapanınca pencere de kapanır. Yoksa yükleme sürerken sekme değişince
     * pencereyi kapatacak gözlemci de gidiyor, kapatılamaz pencere ekranda kalıp dokunuşları ve geri
     * tuşunu yutuyordu (CI'da API 23: geri tuşu Podcast'ten Makaleler'e dönmedi).
     */
    fun attachTo(owner: LifecycleOwner) {
        owner.lifecycle.addObserver(LifecycleEventObserver { _, event ->
            // ON_STOP: ekran geçiş animasyonu bitmeden (ON_DESTROY gecikir) pencere kapanmalı, yoksa geri tuşunu yutar.
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_DESTROY) cancelNowDialog()
        })
    }

    fun showDialog() {
        if (!prosses) {
            alertDialog.setCancelable(false)
            alertDialog.show()
            prosses = true
        }
    }

    fun cancelNowDialog() {
        handler.removeCallbacksAndMessages(null)
        if (alertDialog.isShowing) alertDialog.cancel()
        prosses = false
    }

    private val handler = Handler(android.os.Looper.getMainLooper())

    fun cancelDelayDialog() {
        handler.postDelayed({
            if (alertDialog.isShowing) alertDialog.cancel()
            prosses = false
        }, 600)
    }

}