package org.gelecekbilimde.data.feed

import retrofit2.http.GET
import retrofit2.http.Query

/** Gelecek Bilimde backend'inin bilim akışı uç noktaları. */
interface FeedApi {

    @GET("api/v1/feed")
    suspend fun getFeed(
        @Query("type") type: String?,
        @Query("category") category: String?,
        @Query("language") language: String?,
        @Query("sourceId") sourceIds: List<String>?,
        @Query("city") city: String?,
        @Query("online") online: Boolean?,
        @Query("q") search: String?,
        @Query("page") page: Int,
        @Query("size") size: Int = 20
    ): FeedEnvelope<FeedPage>

    @GET("api/v1/feed/filters")
    suspend fun getFilters(): FeedEnvelope<FeedFilters>
}
