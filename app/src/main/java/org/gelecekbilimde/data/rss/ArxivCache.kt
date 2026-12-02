package org.gelecekbilimde.data.rss

import java.io.File

/**
 * Son başarılı arXiv RSS yanıtı. arXiv'in günlük akışı yalnızca duyuru günlerinde dolar (hafta sonları boş gelir);
 * akış boşsa ya da istek düşerse, aynı alan seçimine ait son liste gösterilir.
 */
class ArxivCache(private val dir: File) {

    private val body get() = File(dir, "arxiv-son.xml")
    private val key get() = File(dir, "arxiv-son.url")

    fun save(url: String, bytes: ByteArray) {
        runCatching {
            dir.mkdirs()
            body.writeBytes(bytes)
            key.writeText(url)
        }
    }

    /** Yalnızca aynı adres (aynı alan seçimi) için kaydedilmiş yanıt; yoksa null. */
    fun load(url: String): ByteArray? = runCatching {
        if (key.readText() == url) body.readBytes() else null
    }.getOrNull()
}
