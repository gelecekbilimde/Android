package org.gelecekbilimde.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

/**
 * Oynatıcıya giden öğeler. Kontrolcü → oturum geçişinde [MediaItem.LocalConfiguration] taşınmadığı için
 * asıl adres [MediaItem.RequestMetadata.mediaUri]'de durur; [PlaybackService] öğeyi buradan yeniden kurar.
 */
object PlayerMedia {

    const val SCHEME_YOUTUBE = "gelecekbilimde-youtube"
    const val EXTRA_KIND = "kind"
    const val KIND_PODCAST = "podcast"
    const val KIND_YOUTUBE = "youtube"

    fun podcast(id: String, audioUrl: String, title: String, artist: String, artworkUrl: String?): MediaItem =
        MediaItem.Builder()
            .setMediaId("podcast:$id")
            .setRequestMetadata(
                MediaItem.RequestMetadata.Builder()
                    .setMediaUri(Uri.parse(audioUrl))
                    .setExtras(Bundle().apply { putString(EXTRA_KIND, KIND_PODCAST) })
                    .build()
            )
            .setMediaMetadata(metadata(title, artist, artworkUrl))
            .build()

    /** YouTube videosu; [audioOnly] true ise yalnızca ses akışı çalınır (F-Droid). */
    fun youtube(videoId: String, audioOnly: Boolean, title: String? = null, artworkUrl: String? = null): MediaItem =
        MediaItem.Builder()
            .setMediaId("youtube:$videoId:${if (audioOnly) "audio" else "video"}")
            .setRequestMetadata(
                MediaItem.RequestMetadata.Builder()
                    .setMediaUri(Uri.parse("$SCHEME_YOUTUBE://$videoId?audio=$audioOnly"))
                    .setExtras(Bundle().apply { putString(EXTRA_KIND, KIND_YOUTUBE) })
                    .build()
            )
            .setMediaMetadata(
                metadata(title ?: "Gelecek Bilimde", "Gelecek Bilimde",
                    artworkUrl ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg")
            )
            .build()

    fun youtubeId(item: MediaItem?): String? {
        val uri = item?.requestMetadata?.mediaUri ?: return null
        return if (uri.scheme == SCHEME_YOUTUBE) uri.host else null
    }

    fun isAudioOnly(item: MediaItem?): Boolean =
        item?.requestMetadata?.mediaUri?.getQueryParameter("audio") == "true"

    private fun metadata(title: String, artist: String, artworkUrl: String?) =
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setArtworkUri(artworkUrl?.let(Uri::parse))
            .build()
}
