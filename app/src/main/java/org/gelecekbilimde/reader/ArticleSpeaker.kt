package org.gelecekbilimde.reader

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.text.HtmlCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.gelecekbilimde.R
import org.gelecekbilimde.player.PlayerConnection
import org.gelecekbilimde.player.PlayerMedia
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Makaleyi "podcast gibi" dinletir. Ses, telefonun kendi metin okuma motoruyla (Android TextToSpeech;
 * Google ses hizmetleri, RHVoice, eSpeak…) cihazda üretilir; harici bir model ya da lisans gerekmez.
 *
 * Metin cümle sınırlarından parçalara bölünür, her parça dosyaya sentezlenir ve hazır oldukça
 * [org.gelecekbilimde.player.PlaybackService] çalma listesine eklenir. Böylece ilk parça birkaç saniyede
 * başlar; çalma arka planda, bildirim ve kilit ekranı kontrolleriyle, hız ayarıyla sürer.
 */
object ArticleSpeaker {

    sealed interface State {
        data object Idle : State
        data class Preparing(val articleKey: String) : State
        data class Ready(val articleKey: String) : State
        data class Error(val articleKey: String, val reason: Reason) : State
    }

    enum class Reason { NO_ENGINE, NO_TURKISH, FAILED }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var tts: TextToSpeech? = null

    fun mediaIdPrefix(articleKey: String) = "tts:$articleKey:"

    /** Hata kullanıcıya gösterildi; ekran yeniden açılınca tekrar gösterilmesin. */
    fun acknowledgeError() {
        if (_state.value is State.Error) _state.value = State.Idle
    }

    /** Bu makalenin sesi şu an çalma listesinde mi? */
    fun isCurrent(controller: MediaController?, articleKey: String): Boolean =
        controller?.currentMediaItem?.mediaId?.startsWith(mediaIdPrefix(articleKey)) == true

    fun speak(context: Context, articleKey: String, title: String, author: String, html: String, artworkUrl: String?) {
        val app = context.applicationContext
        job?.cancel()
        _state.value = State.Preparing(articleKey)
        job = scope.launch {
            var disconnect: (() -> Unit)? = null
            try {
                val engine = tts ?: initTts(app) ?: run {
                    _state.value = State.Error(articleKey, Reason.NO_ENGINE); return@launch
                }
                tts = engine
                val lang = engine.setLanguage(Locale("tr", "TR"))
                if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) {
                    _state.value = State.Error(articleKey, Reason.NO_TURKISH); return@launch
                }

                val chunks = chunk(listOf(title, author.takeIf { it.isNotBlank() }?.let { "Yazan: $it." }).filterNotNull()
                    .joinToString("\n") + "\n" + plainText(html), engine.maxInput())
                val dir = File(app.cacheDir, "tts").apply { deleteRecursively(); mkdirs() }

                val controller = connect(app).also { c -> disconnect = { c.release() } }
                controller.stop()
                controller.clearMediaItems()

                chunks.forEachIndexed { index, text ->
                    val file = File(dir, "${articleKey.hashCode()}_$index.wav")
                    synthesize(engine, text, file)
                    controller.addMediaItem(item(articleKey, index, chunks.size, file, title, app, artworkUrl))
                    if (index == 0) {
                        controller.prepare()
                        controller.play()
                        _state.value = State.Ready(articleKey)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                _state.value = State.Error(articleKey, Reason.FAILED)
            } finally {
                disconnect?.invoke()
            }
        }
    }

    private fun item(key: String, index: Int, total: Int, file: File, title: String, context: Context, artwork: String?): MediaItem {
        val uri = Uri.fromFile(file)
        return MediaItem.Builder()
            .setMediaId("${mediaIdPrefix(key)}$index")
            .setRequestMetadata(
                MediaItem.RequestMetadata.Builder()
                    .setMediaUri(uri)
                    .setExtras(Bundle().apply { putString(PlayerMedia.EXTRA_KIND, "tts") })
                    .build()
            )
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(context.getString(R.string.listen_artist))
                    .setTrackNumber(index + 1)
                    .setTotalTrackCount(total)
                    .setArtworkUri(artwork?.let(Uri::parse))
                    .build()
            )
            .build()
    }

    private suspend fun connect(context: Context): MediaController = suspendCancellableCoroutine { cont ->
        val release = PlayerConnection.connect(context) { cont.resume(it) }
        cont.invokeOnCancellation { release() }
    }

    private suspend fun initTts(context: Context): TextToSpeech? = suspendCancellableCoroutine { cont ->
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (cont.isActive) cont.resume(if (status == TextToSpeech.SUCCESS) engine else null)
        }
    }

    private suspend fun synthesize(engine: TextToSpeech, text: String, file: File) = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val id = file.name
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(Unit) }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == id && cont.isActive) cont.resumeWith(Result.failure(IllegalStateException("TTS failed")))
                }
            })
            if (engine.synthesizeToFile(text, null, file, id) != TextToSpeech.SUCCESS) {
                cont.resumeWith(Result.failure(IllegalStateException("synthesizeToFile failed")))
            }
        }
    }

    private fun TextToSpeech.maxInput() = runCatching { TextToSpeech.getMaxSpeechInputLength() }.getOrDefault(4000).coerceAtMost(3000)

    /** HTML'i okunacak düz metne çevirir (başlıklar ve paragraflar ayrı satırlarda). */
    internal fun plainText(html: String): String {
        val cleaned = html
            .replace(Regex("(?is)<(script|style|figure|figcaption|table)[^>]*>.*?</\\1>"), " ")
            .replace(Regex("(?i)</(p|h[1-6]|li|blockquote|div)>"), "\n")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
        return HtmlCompat.fromHtml(cleaned, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
            .replace(Regex("\\[\\d+]"), "") // kaynak numaraları [1]
            .replace('￼', ' ')
            .lines().map { it.trim() }.filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    /** Metni cümle sınırlarından [max] karakteri aşmayan parçalara böler; ilk parça hızlı başlasın diye kısa. */
    internal fun chunk(text: String, max: Int): List<String> {
        val sentences = Regex("(?<=[.!?…:])\\s+|\\n+").split(text).map { it.trim() }.filter { it.isNotEmpty() }
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        for (s in sentences) {
            val limit = if (out.isEmpty()) minOf(max, 600) else max
            if (sb.isNotEmpty() && sb.length + s.length + 1 > limit) {
                out += sb.toString(); sb.clear()
            }
            if (s.length > max) {
                s.chunked(max).forEach { out += it }
            } else {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(s)
            }
        }
        if (sb.isNotEmpty()) out += sb.toString()
        return out
    }
}
