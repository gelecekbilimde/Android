package org.gelecekbilimde.ui.fragments.videos

import android.annotation.SuppressLint
import android.content.Context
import android.widget.Toast
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.launch
import org.gelecekbilimde.BuildConfig
import org.gelecekbilimde.data.entity.Video
import org.gelecekbilimde.data.rss.RssFeedRepository
import org.gelecekbilimde.repository.VideoRepository
import org.gelecekbilimde.util.NetworkUtil
import org.gelecekbilimde.util.StringExtension.Companion.htmlToString
import java.io.IOException
import java.text.SimpleDateFormat
import javax.inject.Inject

/**
 *
 * @author ferhatozcelik
 * @since 2023-04-02
 */

@HiltViewModel
class VideosViewModel @Inject constructor(
    private val videoRepository: VideoRepository,
    private val rssFeedRepository: RssFeedRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    var isProgressBarStatus: MutableLiveData<Boolean> = MutableLiveData()
    var totalResults: MutableLiveData<Int> = MutableLiveData()
    var nextPageToken: String? = null

    fun getVideo() = videoRepository.getVideo()

    fun getVideoData(pageToken: String?, flush: Boolean) = viewModelScope.launch {
        if (flush){
            isProgressBarStatus.postValue(true)
        }
        safeArticleData(pageToken, flush)
    }

    fun saveBookmarks(video: Video) = viewModelScope.launch {
        videoRepository.insertBookmark(video)
    }

    @SuppressLint("SimpleDateFormat")
    private suspend fun safeArticleData(pageToken: String?, flush: Boolean) {
        try {
            if (NetworkUtil.hasInternetConnection(context)) {
                if (!hasYoutubeApiKey) {
                    // API anahtarı yok (ör. F-Droid derlemesi): kanalın herkese açık RSS akışını kullan.
                    loadFromRss(pageToken, flush)
                    return
                }
                val response = videoRepository.getVideos(BuildConfig.YOUTUBE_API_KEY, BuildConfig.PLAYLIST_ID, pageToken)
                if (!response.isSuccessful && pageToken == null) {
                    // Geçersiz/kısıtlı anahtar veya kota: RSS'e geç.
                    loadFromRss(pageToken, flush)
                    return
                }
                if (response.isSuccessful) {
                    response.body()?.let { resultResponse ->
                        nextPageToken = resultResponse.nextPageToken
                        totalResults.postValue(resultResponse.pageInfo?.totalResults!!)
                        val tempList = mutableListOf<Video>()


                        for (item in resultResponse.items!!) {
                            if (item.snippet?.resourceId?.videoId != null) {
                                val isBookmarks = item.snippet.resourceId.videoId in videoRepository.getBookmarkArticle()
                                tempList.add(
                                    Video(
                                        videoId = item.snippet.resourceId.videoId,
                                        videoTitle = item.snippet.title?.htmlToString(),
                                        videoDescription = item.snippet.description?.htmlToString(),
                                        videoUrl = "https://www.youtube.com/watch?v=" + (item.snippet.resourceId.videoId),
                                        videoThumbnailUrl = item.snippet.thumbnails?.high?.url!!,
                                        channelTitle = item.snippet.channelTitle,
                                        isBookmark = isBookmarks,
                                        videoCreateAtDate = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'").parse(item.snippet.publishedAt.toString()
                                        )
                                    )
                                )
                            }
                        }

                        videoRepository.flushArticleInsert(tempList.toList(), flush)
                        isProgressBarStatus.postValue(false)
                    } ?: isProgressBarStatus.postValue(false)
                } else {
                    isProgressBarStatus.postValue(false)
                }
            } else {
                isProgressBarStatus.postValue(false)
                Toast.makeText(context, "İnternet bağlantısı yok", Toast.LENGTH_SHORT).show()
            }
        } catch (ex: Exception) {
            isProgressBarStatus.postValue(false)
            when (ex) {
                is IOException -> {
                    Toast.makeText(context, "Bağlantı hatası, lütfen tekrar deneyin", Toast.LENGTH_SHORT).show()
                }
                else -> {
                    Toast.makeText(context, "Bir hata oluştu, lütfen tekrar deneyin", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }


    private val hasYoutubeApiKey: Boolean
        get() = BuildConfig.YOUTUBE_API_KEY.isNotBlank() &&
            BuildConfig.YOUTUBE_API_KEY !in setOf("not-configured", "ci-placeholder", "TODO")

    /** RSS yalnızca son ~15 videoyu verir; sonraki sayfa yoktur. */
    private suspend fun loadFromRss(pageToken: String?, flush: Boolean) {
        if (pageToken != null) {
            isProgressBarStatus.postValue(false)
            return
        }
        val bookmarks = videoRepository.getBookmarkArticle()
        val videos = rssFeedRepository.youtubeVideos().map { entry ->
            val id = entry.videoId!!
            Video(
                videoId = id,
                videoTitle = entry.title,
                videoDescription = entry.summary,
                videoUrl = "https://www.youtube.com/watch?v=$id",
                videoThumbnailUrl = entry.imageUrl ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                channelTitle = "Gelecek Bilimde",
                isBookmark = id in bookmarks,
                videoCreateAtDate = entry.published
            )
        }
        nextPageToken = null
        totalResults.postValue(videos.size)
        videoRepository.flushArticleInsert(videos, flush)
        isProgressBarStatus.postValue(false)
    }

}
