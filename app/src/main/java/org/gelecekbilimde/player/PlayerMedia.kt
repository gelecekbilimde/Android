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

    /** Bölüm notları ve yayın tarihi gibi AntennaPod tarzı bilgiler [MediaMetadata.extras]'ta taşınır. */
    const val EXTRA_SHOW_NOTES = "show_notes"
    const val EXTRA_PUBLISHED_AT = "published_at"
    const val EXTRA_DURATION_SECONDS = "duration_seconds"
    const val EXTRA_EPISODE_NUMBER = "episode_number"

    fun podcast(episode: org.gelecekbilimde.data.podcast.PodcastEpisode, podcastTitle: String, author: String): MediaItem {
        val extras = Bundle().apply {
            putString(EXTRA_SHOW_NOTES, episode.description)
            episode.publishedAt?.let { putLong(EXTRA_PUBLISHED_AT, it.time) }
            episode.durationSeconds?.let { putLong(EXTRA_DURATION_SECONDS, it) }
            episode.episodeNumber?.let { putInt(EXTRA_EPISODE_NUMBER, it) }
        }
        val calendar = episode.publishedAt?.let { java.util.Calendar.getInstance().apply { time = it } }
        val metadata = MediaMetadata.Builder()
            .setTitle(episode.title)
            .setArtist(author)
            .setAlbumTitle(podcastTitle)
            .setAlbumArtist(author)
            .setArtworkUri(episode.imageUrl?.let(Uri::parse))
            .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
            .setTrackNumber(episode.episodeNumber)
            .setReleaseYear(calendar?.get(java.util.Calendar.YEAR))
            .setReleaseMonth(calendar?.get(java.util.Calendar.MONTH)?.plus(1))
            .setReleaseDay(calendar?.get(java.util.Calendar.DAY_OF_MONTH))
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId("podcast:${episode.id}")
            .setRequestMetadata(
                MediaItem.RequestMetadata.Builder()
                    .setMediaUri(Uri.parse(episode.audioUrl))
                    .setExtras(Bundle().apply { putString(EXTRA_KIND, KIND_PODCAST) })
                    .build()
            )
            .setMediaMetadata(metadata)
            .build()
    }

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
