package org.gelecekbilimde.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType

/**
 * YouTube videosunun oynatılabilir akış adreslerini NewPipeExtractor ile çözer (LibreTube/NewPipe gibi).
 * Yalnızca F-Droid sürümünde.
 */
object YoutubeStreams {

    data class Streams(
        val title: String,
        val uploader: String,
        val thumbnailUrl: String?,
        /** Canlı yayınlarda HLS adresi. */
        val hlsUrl: String?,
        /** Yalnızca görüntü (ya da ses+görüntü) akışı; yalnızca ses kipinde null. */
        val videoUrl: String?,
        /** Ses akışı; [videoUrl] sesi de içeriyorsa null. */
        val audioUrl: String?,
    )

    @Volatile
    private var initialized = false

    private fun init() {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                // Türkçe: YouTube açıklamayı ve başlığı kullanıcının diline otomatik çevirmesin (ör. İngilizce).
                NewPipe.init(
                    NewPipeDownloader(),
                    org.schabi.newpipe.extractor.localization.Localization("tr", "TR"),
                    org.schabi.newpipe.extractor.localization.ContentCountry("TR"),
                )
                initialized = true
            }
        }
    }

    data class Details(val title: String, val uploader: String, val description: CharSequence, val uploadDate: Long)

    /** Videonun altında gösterilecek başlık, kanal, tarih ve açıklama. */
    suspend fun details(videoId: String): Details = withContext(Dispatchers.IO) {
        init()
        val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
        val description = info.description
        // YouTube açıklaması HTML olarak gelir (bağlantılar <a>, satır sonları <br>).
        val raw = description?.content.orEmpty()
        val text: CharSequence =
            if (raw.contains('<')) org.gelecekbilimde.ui.activitys.videoplayer.VideoDetails.html(raw) else raw
        val date = runCatching { info.uploadDate?.offsetDateTime()?.toInstant()?.toEpochMilli() }.getOrNull() ?: 0L
        Details(info.name, info.uploaderName, text, date)
    }

    suspend fun resolve(videoId: String, audioOnly: Boolean): Streams = withContext(Dispatchers.IO) {
        init()
        val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
        val thumbnail = info.thumbnails.maxByOrNull { it.height }?.url
        val isLive = info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM
        if (isLive && info.hlsUrl.isNotBlank()) {
            return@withContext Streams(info.name, info.uploaderName, thumbnail, info.hlsUrl, null, null)
        }

        val audio = info.audioStreams
            .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.content.isNotBlank() }
            // Önce M4A (her cihazda çözülür), sonra en yüksek bit hızı.
            .sortedWith(compareByDescending<org.schabi.newpipe.extractor.stream.AudioStream> { it.format == MediaFormat.M4A }
                .thenByDescending { it.averageBitrate })
            .firstOrNull()

        if (audioOnly) {
            requireNotNull(audio) { "Ses akışı bulunamadı" }
            return@withContext Streams(info.name, info.uploaderName, thumbnail, null, null, audio.content)
        }

        val videoOnly = info.videoOnlyStreams
            .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.content.isNotBlank() && it.height in 1..1080 }
            .sortedWith(compareByDescending<org.schabi.newpipe.extractor.stream.VideoStream> { it.height }
                .thenByDescending { it.format == MediaFormat.MPEG_4 })
            .firstOrNull()
        if (videoOnly != null && audio != null) {
            return@withContext Streams(info.name, info.uploaderName, thumbnail, null, videoOnly.content, audio.content)
        }

        // Ses ve görüntü bir arada (genelde 360p) yedek akış.
        val muxed = info.videoStreams
            .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.content.isNotBlank() }
            .maxByOrNull { it.height }
        requireNotNull(muxed) { "Oynatılabilir akış bulunamadı" }
        Streams(info.name, info.uploaderName, thumbnail, null, muxed.content, null)
    }
}
