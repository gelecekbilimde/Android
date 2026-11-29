package org.gelecekbilimde.di

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.gelecekbilimde.data.remote.AppApi
import org.gelecekbilimde.data.remote.GoogleApiAppIdentityInterceptor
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
        // Yayın sürümünde istek ayrıntıları (API anahtarı içeren adresler) loglanmaz.
        val level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY else HttpLoggingInterceptor.Level.NONE
        return HttpLoggingInterceptor().setLevel(level)
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(logging: HttpLoggingInterceptor, @ApplicationContext context: Context): OkHttpClient{
        return OkHttpClient.Builder()
            .addInterceptor(GoogleApiAppIdentityInterceptor(context))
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
