package org.gelecekbilimde.data.interest

import android.content.Context
import com.google.gson.Gson
import dagger.hilt.android.qualifiers.ApplicationContext
import org.gelecekbilimde.data.feed.FeedItem
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.pow

/** [InterestEngine]'i cihazda saklar ve akış öğelerine uygular. */
@Singleton
class InterestModel @Inject constructor(@ApplicationContext context: Context) {

    private val file = File(context.filesDir, "interest_model.json")
    private val gson = Gson()
    private var engine: InterestEngine = load()

    @androidx.annotation.Keep
    private class Saved(
        val weights: Map<String, Float>? = null,
        val learned: Int = 0,
        val reacted: Int = 0,
        val reactions: Map<String, Int>? = null,
        val seen: List<String>? = null
    )

    private fun load(): InterestEngine = runCatching {
        val saved = gson.fromJson(file.readText(), Saved::class.java)
        InterestEngine(
            HashMap(saved.weights.orEmpty()), saved.learned, saved.reacted,
            HashMap(saved.reactions.orEmpty()), HashSet(saved.seen.orEmpty())
        )
    }.getOrElse { InterestEngine() }

    @Synchronized
    private fun save() {
        runCatching {
            file.writeText(gson.toJson(Saved(engine.weights, engine.learned, engine.reacted, engine.reactions, engine.seen.toList())))
        }
    }

    val isEmpty: Boolean @Synchronized get() = engine.isEmpty
    val learned: Int @Synchronized get() = engine.learned
    val reacted: Int @Synchronized get() = engine.reacted

    private fun text(item: FeedItem) = listOfNotNull(item.title, item.summary).joinToString(" ")
    private fun authors(item: FeedItem) = item.authors?.split(", ").orEmpty()

    @Synchronized
    fun reactionFor(item: FeedItem): Int = engine.reactions[item.url] ?: 0

    @Synchronized
    fun react(item: FeedItem, reaction: Int) {
        engine.react(item.url, reaction, text(item), authors(item), item.category)
        save()
    }

    @Synchronized
    fun noteOpened(item: FeedItem) {
        engine.noteRead(item.url, text(item), authors(item), item.category)
        save()
    }

    @Synchronized
    fun noteDownloaded(item: FeedItem) {
        // Açılırken sayılmış olabilir; indirme ek, daha güçlü bir işarettir.
        engine.learn(text(item), authors(item), item.category, InterestEngine.DOWNLOAD_WEIGHT)
        save()
    }

    /** "Sonra oku" için kaydetmek de indirmek gibi güçlü bir ilgi işaretidir. */
    @Synchronized
    fun noteSaved(item: FeedItem) {
        engine.learn(text(item), authors(item), item.category, InterestEngine.DOWNLOAD_WEIGHT)
        save()
    }

    @Synchronized
    fun importLibrary(text: String): Int {
        val count = engine.importLibrary(BibParser.parse(text))
        if (count > 0) save()
        return count
    }

    /** Yedek için modelin JSON'u (model boşsa null). */
    @Synchronized
    fun exportJson(): String? =
        if (engine.isEmpty && engine.learned == 0) null
        else gson.toJson(Saved(engine.weights, engine.learned, engine.reacted, engine.reactions, engine.seen.toList()))

    /** Yedekten modeli geri yükler. */
    @Synchronized
    fun importJson(json: String): Boolean = runCatching {
        val saved = gson.fromJson(json, Saved::class.java)
        engine = InterestEngine(
            HashMap(saved.weights.orEmpty()), saved.learned, saved.reacted,
            HashMap(saved.reactions.orEmpty()), HashSet(saved.seen.orEmpty())
        )
        save()
        true
    }.getOrDefault(false)

    @Synchronized
    fun reset() {
        engine.reset()
        save()
    }

    /**
     * Sana göre sıralama: ilgi puanı yüksek ve yeni olanlar önce. "Daha az böyle" denenlere benzeyenler
     * (eksi puan) ve tepki verilmiş içerikler listeye girmez. Her öğeye "eşleşen: …" gerekçesi eklenir.
     */
    @Synchronized
    fun rank(items: List<FeedItem>, now: Long = System.currentTimeMillis(), publishedMillis: (FeedItem) -> Long?): List<FeedItem> =
        items.mapNotNull { item ->
            if ((engine.reactions[item.url] ?: 0) < 0) return@mapNotNull null
            val score = engine.score(text(item), authors(item), item.category)
            if (score <= 0f) return@mapNotNull null
            val ageDays = publishedMillis(item)?.let { ((now - it) / 86_400_000.0).coerceAtLeast(0.0) } ?: 7.0
            // Bir haftada yarıya inen tazelik çarpanı.
            val ranked = score * 0.5.pow(ageDays / 7.0).toFloat()
            val reasons = engine.reasons(text(item))
            Triple(item.copy(reason = reasons.takeIf { it.isNotEmpty() }?.joinToString(", ")), ranked, score)
        }.sortedByDescending { it.second }.map { it.first }
}
