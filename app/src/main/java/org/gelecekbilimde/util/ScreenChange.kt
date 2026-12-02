package org.gelecekbilimde.util

import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager

/**
 * Ekranın içeriği bütünüyle değiştiğinde (sekme, Hakkında, Kaydedilenler sekmesi) erişilebilirlik
 * hizmetlerine haber verir.
 *
 * Android 6'da bu olmadan TalkBack ve UI Automator ekranın eski hâlini görmeye devam edebiliyordu:
 * CI'da (API 23) uygulamadaki liste görünür ve doluyken erişilebilirlik ağacı hâlâ eski, boş görünümü
 * gösteriyordu. TYPE_WINDOW_STATE_CHANGED hizmetlerin önbelleğini tazeler.
 */
fun View.announceScreenChange() {
    val manager = context.getSystemService(AccessibilityManager::class.java) ?: return
    if (!manager.isEnabled) return
    post { sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) }
}
