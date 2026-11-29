package org.gelecekbilimde.theme

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.DynamicColorsOptions
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.gelecekbilimde.R

/**
 * Görünüm ayarları: açık / koyu / sistem ve Klasik ya da Material You renkleri.
 */
object ThemePreferences {

    private const val PREFS = "gorunum"
    private const val KEY_NIGHT_MODE = "gece_modu"
    private const val KEY_MATERIAL_YOU = "material_you"

    private val nightModes = intArrayOf(
        AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
        AppCompatDelegate.MODE_NIGHT_NO,
        AppCompatDelegate.MODE_NIGHT_YES,
    )

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun nightMode(context: Context): Int =
        prefs(context).getInt(KEY_NIGHT_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
            .takeIf { it in nightModes } ?: AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM

    fun isMaterialYouAvailable(): Boolean = DynamicColors.isDynamicColorAvailable()

    fun useMaterialYou(context: Context): Boolean =
        isMaterialYouAvailable() && prefs(context).getBoolean(KEY_MATERIAL_YOU, false)

    /** Application.onCreate'te çağrılır. */
    fun apply(app: Application) {
        AppCompatDelegate.setDefaultNightMode(nightMode(app))
        DynamicColors.applyToActivitiesIfAvailable(
            app,
            DynamicColorsOptions.Builder()
                .setThemeOverlay(R.style.ThemeOverlay_GelecekBilimde_MaterialYou)
                .setPrecondition { activity, _ -> useMaterialYou(activity) }
                .build()
        )
    }

    fun nightModeLabel(context: Context): String =
        context.resources.getStringArray(R.array.theme_night_modes)[nightModes.indexOf(nightMode(context)).coerceAtLeast(0)]

    fun colorLabel(context: Context): String =
        context.getString(if (useMaterialYou(context)) R.string.theme_colors_material_you else R.string.theme_colors_classic)

    fun showNightModeDialog(activity: Activity, onChanged: () -> Unit = {}) {
        val current = nightModes.indexOf(nightMode(activity)).coerceAtLeast(0)
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.theme_night_mode_title)
            .setSingleChoiceItems(R.array.theme_night_modes, current) { dialog, which ->
                dialog.dismiss()
                if (which == current) return@setSingleChoiceItems
                prefs(activity).edit().putInt(KEY_NIGHT_MODE, nightModes[which]).apply()
                onChanged()
                // AppCompat açık etkinlikleri kendisi yeniden oluşturur.
                AppCompatDelegate.setDefaultNightMode(nightModes[which])
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun showColorDialog(activity: Activity, onChanged: () -> Unit = {}) {
        val current = if (useMaterialYou(activity)) 1 else 0
        val items = arrayOf(
            activity.getString(R.string.theme_colors_classic),
            activity.getString(R.string.theme_colors_material_you),
        )
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.theme_colors_title)
            .setSingleChoiceItems(items, current) { dialog, which ->
                dialog.dismiss()
                if (which == current) return@setSingleChoiceItems
                prefs(activity).edit().putBoolean(KEY_MATERIAL_YOU, which == 1).apply()
                onChanged()
                activity.recreate()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
