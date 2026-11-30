package org.gelecekbilimde.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy

/**
 * F-Droid sürümü: YouTube videoları NewPipeExtractor + Media3 ile uygulamanın kendi oynatıcısında,
 * resim içinde resim ve yalnızca ses (arka planda) kipleriyle çalınır.
 */
@OptIn(UnstableApi::class)
object PlayerFlavor {

    const val NATIVE_YOUTUBE = true
    private const val EXTRA_AUDIO_URL = "audioUrl"

    fun mediaSourceFactory(context: Context): MediaSource.Factory {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(NewPipeDownloader.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
        return MergingFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)))
    }

    suspend fun resolve(context: Context, item: MediaItem): MediaItem {
        val uri = item.requestMetadata.mediaUri ?: return item
        if (uri.scheme != PlayerMedia.SCHEME_YOUTUBE) return item.buildUpon().setUri(uri).build()

        val videoId = requireNotNull(uri.host)
        val audioOnly = uri.getQueryParameter("audio") == "true"
        val streams = YoutubeStreams.resolve(videoId, audioOnly)
        val metadata = item.mediaMetadata.buildUpon()
            .setTitle(streams.title)
            .setArtist(streams.uploader)
            .apply { streams.thumbnailUrl?.let { setArtworkUri(Uri.parse(it)) } }
            .build()
        val builder = item.buildUpon().setMediaMetadata(metadata)
        return when {
            streams.hlsUrl != null -> builder.setUri(streams.hlsUrl).setMimeType(MimeTypes.APPLICATION_M3U8).build()
            streams.videoUrl != null -> builder.setUri(streams.videoUrl)
                .setRequestMetadata(
                    item.requestMetadata.buildUpon()
                        .setExtras(Bundle(item.requestMetadata.extras ?: Bundle()).apply {
                            putString(EXTRA_AUDIO_URL, streams.audioUrl)
                        })
                        .build()
                )
                .build()
            else -> builder.setUri(requireNotNull(streams.audioUrl)).build()
        }
    }

    fun nativeVideoIntent(context: Context, youtubeId: String): Intent =
        Intent(context, NativeVideoPlayerActivity::class.java).putExtra(NativeVideoPlayerActivity.EXTRA_VIDEO_ID, youtubeId)

    /** Ayrı görüntü + ses akışlarını tek kaynakta birleştirir (YouTube 360p üstünü ayrı veriyor). */
    private class MergingFactory(private val base: MediaSource.Factory) : MediaSource.Factory {
        override fun createMediaSource(mediaItem: MediaItem): MediaSource {
            val audioUrl = mediaItem.requestMetadata.extras?.getString(EXTRA_AUDIO_URL)
                ?: return base.createMediaSource(mediaItem)
            return MergingMediaSource(
                /* adjustPeriodTimeOffsets = */ true,
                /* clipDurations = */ true,
                base.createMediaSource(mediaItem),
                base.createMediaSource(MediaItem.fromUri(audioUrl))
            )
        }

        override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider) = apply {
            base.setDrmSessionManagerProvider(provider)
        }

        override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy) = apply {
            base.setLoadErrorHandlingPolicy(policy)
        }

        override fun getSupportedTypes(): IntArray = base.supportedTypes
    }
}
