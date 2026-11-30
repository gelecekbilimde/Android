package org.gelecekbilimde.reader

import android.content.Context
import androidx.core.content.ContextCompat
import org.gelecekbilimde.R

/**
 * Makale okuma ayarları (e-kitap okuyucularındaki gibi): yazı boyutu, yazı tipi, satır aralığı,
 * kenar boşluğu, hizalama ve okuma teması. Makale WebView'ına CSS olarak uygulanır.
 */
object ReaderPreferences {

    enum class Font(val css: String, val label: Int) {
        SANS("'Roboto', 'Noto Sans', sans-serif", R.string.reader_font_sans),
        SERIF("'Noto Serif', 'Georgia', serif", R.string.reader_font_serif),
        POPPINS("'Poppins', sans-serif", R.string.reader_font_brand),
        MONO("'Roboto Mono', 'Noto Sans Mono', monospace", R.string.reader_font_mono),
    }

    enum class Theme(val label: Int) { APP(R.string.reader_theme_app), LIGHT(R.string.reader_theme_light), SEPIA(R.string.reader_theme_sepia), DARK(R.string.reader_theme_dark), BLACK(R.string.reader_theme_black) }

    data class Settings(
        /** Yüzde; 100 = 17 px. */
        val textScale: Int = 100,
        val font: Font = Font.SANS,
        /** 140 = 1.4 */
        val lineHeight: Int = 165,
        /** Yatay boşluk (px). */
        val margin: Int = 16,
        val justify: Boolean = false,
        val theme: Theme = Theme.APP,
    )

    const val MIN_SCALE = 70
    const val MAX_SCALE = 200
    val LINE_HEIGHTS = intArrayOf(140, 165, 190, 220)
    val MARGINS = intArrayOf(8, 16, 28)

    private const val PREFS = "okuma_ayarlari"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): Settings {
        val p = prefs(context)
        val d = Settings()
        return Settings(
            textScale = p.getInt("scale", d.textScale).coerceIn(MIN_SCALE, MAX_SCALE),
            font = runCatching { Font.valueOf(p.getString("font", d.font.name)!!) }.getOrDefault(d.font),
            lineHeight = p.getInt("line", d.lineHeight),
            margin = p.getInt("margin", d.margin),
            justify = p.getBoolean("justify", d.justify),
            theme = runCatching { Theme.valueOf(p.getString("theme", d.theme.name)!!) }.getOrDefault(d.theme),
        )
    }

    fun save(context: Context, s: Settings) {
        prefs(context).edit()
            .putInt("scale", s.textScale)
            .putString("font", s.font.name)
            .putInt("line", s.lineHeight)
            .putInt("margin", s.margin)
            .putBoolean("justify", s.justify)
            .putString("theme", s.theme.name)
            .apply()
    }

    data class Colors(val background: Int, val text: Int, val link: Int)

    fun colors(context: Context, theme: Theme): Colors = when (theme) {
        Theme.APP -> Colors(
            ContextCompat.getColor(context, R.color.background),
            ContextCompat.getColor(context, R.color.color_primary_dark),
            ContextCompat.getColor(context, R.color.color_primary),
        )
        Theme.LIGHT -> Colors(0xFFFFFFFF.toInt(), 0xFF1B1B1F.toInt(), 0xFF096882.toInt())
        Theme.SEPIA -> Colors(0xFFF4ECD8.toInt(), 0xFF5B4636.toInt(), 0xFF8A4B08.toInt())
        Theme.DARK -> Colors(0xFF1E2124.toInt(), 0xFFE2E2E6.toInt(), 0xFF88D0EE.toInt())
        Theme.BLACK -> Colors(0xFF000000.toInt(), 0xFFD8D8D8.toInt(), 0xFF88D0EE.toInt())
    }

    /** WebView'a eklenen okuma stili. */
    fun css(context: Context, s: Settings): String {
        val c = colors(context, s.theme)
        val px = 17f * s.textScale / 100f
        val line = s.lineHeight / 100f
        return """
            html,body{background:${hex(c.background)} !important;color:${hex(c.text)} !important;
              margin:0 !important;padding:0 ${s.margin}px !important;-webkit-text-size-adjust:100%;}
            body,p,li,span,td,th,blockquote,figcaption,div,dd,dt{font-family:${s.font.css} !important;
              font-size:${px}px !important;line-height:$line !important;color:${hex(c.text)} !important;}
            p,li{text-align:${if (s.justify) "justify" else "start"} !important;hyphens:auto;-webkit-hyphens:auto;}
            h1,h2,h3,h4,h5,h6{font-family:${s.font.css} !important;color:${hex(c.text)} !important;line-height:1.3 !important;}
            h1{font-size:${px * 1.6f}px !important;} h2{font-size:${px * 1.4f}px !important;}
            h3{font-size:${px * 1.2f}px !important;} h4,h5,h6{font-size:${px * 1.05f}px !important;}
            a{color:${hex(c.link)} !important;}
            img,figure,video,iframe{max-width:100% !important;height:auto !important;border-radius:16px;}
            blockquote{border-left:4px solid ${hex(c.link)};margin-left:0;padding-left:16px;opacity:.9;}
        """.trimIndent().replace("\n", " ")
    }

    fun backgroundColor(context: Context, s: Settings) = colors(context, s.theme).background

    private fun hex(color: Int) = String.format("#%06X", 0xFFFFFF and color)
}
