import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.com.android.application)
    alias(libs.plugins.org.jetbrains.kotlin.android)
    alias(libs.plugins.androidx.navigation.safeargs)
    alias(libs.plugins.com.google.dagger.hilt.android)
    alias(libs.plugins.com.google.devtools.ksp)
    alias(libs.plugins.com.google.services)
    alias(libs.plugins.com.google.firebase.crashlytics)
    id("kotlin-parcelize")
}

// Yapılandırma config/gelecekbilimde-config.properties dosyasından okunur
// (örnek: config/gelecekbilimde-config.properties.example). Dosya yoksa aynı isimli
// ortam değişkenlerine bakılır; böylece CI'da dosya oluşturmadan da build alınabilir.
val configFile = rootProject.file("config/gelecekbilimde-config.properties")
val properties = Properties().apply {
    if (configFile.exists()) {
        FileInputStream(configFile).use { load(it) }
    } else {
        logger.warn("config/gelecekbilimde-config.properties bulunamadı, ortam değişkenleri kullanılacak.")
    }
}

fun config(key: String): String =
    properties.getProperty(key) ?: System.getenv(key)
    ?: throw GradleException(
        "'$key' tanımlı değil. config/gelecekbilimde-config.properties dosyasına veya ortam değişkenlerine ekleyin."
    )

// Release imzası: anahtar bilgileri config dosyasından veya ortam değişkenlerinden gelir.
// Tanımlı değilse release build imzasız üretilir (Android Studio > Generate Signed Bundle ile imzalanabilir).
fun optionalConfig(key: String): String? = properties.getProperty(key) ?: System.getenv(key)
val releaseStoreFile = optionalConfig("RELEASE_STORE_FILE")

hilt {
    enableAggregatingTask = true
}
android {
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
    compileSdk = 35
    namespace = "org.gelecekbilimde"
    defaultConfig {
        applicationId = "com.teyyihan.gelecekbilimde"
        minSdk = 21
        targetSdk = 35
        // Play Console'daki son yayınlanan versionCode'dan büyük olmalı (eski repoda 11 / 2.2.0 idi).
        versionCode = 13
        versionName = "2.3.0"
        multiDexEnabled = true
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        /** Secret Properties**/
        buildConfigField("String", "BASE_URL", "\"${config("BASE_URL")}\"")
        buildConfigField("String", "YOUTUBE_API", "\"${config("YOUTUBE_API")}\"")
        buildConfigField("String", "YOUTUBE_API_KEY", "\"${config("YOUTUBE_API_KEY")}\"")
        buildConfigField("String", "CHANNEL_ID", "\"${config("CHANNEL_ID")}\"")
        buildConfigField("String", "PLAYLIST_ID", "\"${config("PLAYLIST_ID")}\"")
        // Bilim akışı backend adresi; isteğe bağlı (tanımlı değilse Akış ekranı uyarı gösterir).
        buildConfigField("String", "FEED_API_BASE_URL", "\"${optionalConfig("FEED_API_BASE_URL") ?: ""}\"")
        /**Secret Properties**/

    }
    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = optionalConfig("RELEASE_STORE_PASSWORD")
                keyAlias = optionalConfig("RELEASE_KEY_ALIAS")
                keyPassword = optionalConfig("RELEASE_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android.txt"), "proguard-rules.pro")
            if (releaseStoreFile != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }

}
dependencies {

    // Kotlin
    implementation(libs.kotlin.stdlib)
    implementation(libs.core.ktx)
    implementation(libs.appcompat)

    // Material Design
    implementation(libs.material)
    implementation(libs.androidx.viewpager2)

    // ConstraintLayout
    implementation(libs.constraintlayout)

    // Legacy Support Library
    implementation(libs.androidx.legacy.support.v4)

    // Multidex
    implementation(libs.androidx.multidex)

    // DeSugar Use Java 8 language features and APIs
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    // Dagger Hilt
    implementation(libs.hilt)
    ksp(libs.hilt.compiler)

    // Room
    implementation(libs.room)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)

    // Coroutines
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    // Lifecycle Scopes
    implementation(libs.lifecycle)
    implementation(libs.lifecycle.runtime)

    // Retrofit
    implementation(libs.retrofit)
    implementation(libs.converter.gson)
    implementation(libs.logging.interceptor)

    // Navigation
    implementation(libs.navigation)
    implementation(libs.navigation.ui)

    // Glide
    implementation(libs.glide)
    ksp(libs.ksp)


    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.config)
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.inappmessaging)
    implementation(libs.app.update.ktx)
    // implementation(libs.user.messaging.platform)

    implementation(project(":smoothbottombar"))

    //Video Player
    implementation("com.pierfrancescosoffritti.androidyoutubeplayer:core:12.0.0")

}