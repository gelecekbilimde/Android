package org.gelecekbilimde.player

import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource

/**
 * Google Play sürümü: YouTube videoları resmi YouTube oynatıcısında açılır (YouTube Şartları);
 * Media3 oynatıcısı yalnızca podcast bölümlerini çalar.
 */
@OptIn(UnstableApi::class)
object PlayerFlavor {

    /** YouTube videoları uygulamanın kendi (Media3) oynatıcısında açılabiliyor mu? */
    const val NATIVE_YOUTUBE = false

    fun mediaSourceFactory(context: Context): MediaSource.Factory = DefaultMediaSourceFactory(context)

    suspend fun resolve(context: Context, item: MediaItem): MediaItem {
        val uri = item.requestMetadata.mediaUri ?: return item
        require(uri.scheme != PlayerMedia.SCHEME_YOUTUBE) { "YouTube akışları bu sürümde desteklenmiyor" }
        return item.buildUpon().setUri(uri).build()
    }

    fun nativeVideoIntent(context: Context, youtubeId: String): Intent? = null
}
