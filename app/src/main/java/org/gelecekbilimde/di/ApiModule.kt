package org.gelecekbilimde.di

import org.gelecekbilimde.data.remote.AppApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.gelecekbilimde.BuildConfig
import org.gelecekbilimde.data.feed.FeedApi
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Singleton

/**
 *
 * @author ferhatozcelik
 * @since 2023-03-30
 */

@Module
@InstallIn(SingletonComponent::class)
object ApiModule {

    @Provides
    @Singleton
    fun provideLoggingInterceptor(): HttpLoggingInterceptor{
        return HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BODY)
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(logging: HttpLoggingInterceptor): OkHttpClient{
        return OkHttpClient.Builder()
            .addInterceptor(logging)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient): Retrofit {
        return Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .client(client)
            .build()
    }

    @Provides
    @Singleton
    fun provideAppApi(retrofit: Retrofit): AppApi {
        return retrofit.create(AppApi::class.java)
    }

    /**
     * Bilim akışı için ayrı Retrofit: Gelecek Bilimde backend'i (WordPress'ten farklı adres).
     * Adres tanımlı değilse geçersiz bir adres verilir; FeedViewModel bu durumu ekranda gösterir.
     */
    @Provides
    @Singleton
    fun provideFeedApi(client: OkHttpClient): FeedApi {
        val configured = BuildConfig.FEED_API_BASE_URL.trim()
        val baseUrl = when {
            configured.isEmpty() -> "https://feed-api-not-configured.invalid/"
            configured.endsWith("/") -> configured
            else -> "$configured/"
        }
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create())
            .client(client)
            .build()
            .create(FeedApi::class.java)
    }

}
