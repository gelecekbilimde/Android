package org.gelecekbilimde.ui.activitys.videoplayer

import android.content.Context
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import org.gelecekbilimde.repository.VideoRepository
import javax.inject.Inject

/**
 *
 * @author ferhatozcelik
 * @since 2023-04-01
 */

@HiltViewModel
class VideoPlayerViewModel @Inject constructor(
    private val videoRepository: VideoRepository,
    @ApplicationContext private val context: Context,
    private val api: org.gelecekbilimde.data.remote.AppApi,
) : ViewModel() {

    /** YouTube'daki tam açıklama (satır sonlarıyla). API anahtarı yoksa ya da istek başarısızsa null. */
    suspend fun fullDescription(videoId: String): String? = runCatching {
        val key = org.gelecekbilimde.BuildConfig.YOUTUBE_API_KEY
        if (key.isBlank() || key in setOf("not-configured", "ci-placeholder", "TODO")) return@runCatching null
        api.getVideoDetails(key, videoId).body()?.items?.firstOrNull()?.snippet?.description
    }.getOrNull()?.takeIf { it.isNotBlank() }


    fun getVideoById(videoId: String?) = videoRepository.getVideoById(videoId)

    fun getMarkedVideoById(videoId: String?) = videoRepository.getMarkedVideoById(videoId)

}