package org.gelecekbilimde.data.remote

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import okhttp3.Interceptor
import okhttp3.Response
import java.security.MessageDigest

/**
 * Google API isteklerine (YouTube Data API) uygulamanın paket adını ve imza sertifikasının SHA-1
 * parmak izini ekler. Böylece API anahtarı Google Cloud'da "yalnızca bu Android uygulaması"
 * diye kısıtlanabilir; anahtar APK'dan çıkarılsa bile başka uygulamalar kullanamaz.
 */
class GoogleApiAppIdentityInterceptor(context: Context) : Interceptor {

    private val packageName = context.packageName
    private val certSha1: String? = signingCertSha1(context)

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!request.url.host.endsWith("googleapis.com") || certSha1 == null) {
            return chain.proceed(request)
        }
        return chain.proceed(
            request.newBuilder()
                .header("X-Android-Package", packageName)
                .header("X-Android-Cert", certSha1)
                .build()
        )
    }

    private companion object {
        @SuppressLint("PackageManagerGetSignatures")
        @Suppress("DEPRECATION")
        fun signingCertSha1(context: Context): String? = runCatching {
            val pm = context.packageManager
            val signature = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                info.signingInfo?.let { signing ->
                    if (signing.hasMultipleSigners()) signing.apkContentsSigners.firstOrNull()
                    else signing.signingCertificateHistory.lastOrNull()
                }
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
            } ?: return@runCatching null
            MessageDigest.getInstance("SHA-1").digest(signature.toByteArray())
                .joinToString("") { "%02X".format(it) }
        }.getOrNull()
    }
}
