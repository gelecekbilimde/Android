import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.com.android.application)
    alias(libs.plugins.org.jetbrains.kotlin.android)
    alias(libs.plugins.androidx.navigation.safeargs)
    alias(libs.plugins.com.google.dagger.hilt.android)
    alias(libs.plugins.com.google.devtools.ksp)
    alias(libs.plugins.com.google.services) apply false
    id("kotlin-parcelize")
}

// İki dağıtım: "play" (Google Play, Firebase/FCM) ve "fdroid" (Google'sız, UnifiedPush).
// Google eklentileri yalnızca play derlenirken uygulanır; fdroid derlemesi google-services.json gerektirmez.
val isFdroidBuild = gradle.startParameter.taskNames.any { it.contains("fdroid", ignoreCase = true) }
if (!isFdroidBuild) {
    apply(plugin = libs.plugins.com.google.services.get().pluginId)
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
    compileSdk = 36
    namespace = "org.gelecekbilimde"
    defaultConfig {
        applicationId = "com.teyyihan.gelecekbilimde"
        minSdk = 23
        targetSdk = 36
        // Play Console'daki son yayınlanan versionCode'dan büyük olmalı (eski repoda 11 / 2.2.0 idi).
        versionCode = 30
        versionName = "3.4.2"
        multiDexEnabled = true
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["appLabel"] = "@string/app_name"

        /** Secret Properties**/
        buildConfigField("String", "BASE_URL", "\"${config("BASE_URL")}\"")
        buildConfigField("String", "YOUTUBE_API", "\"${config("YOUTUBE_API")}\"")
        buildConfigField("String", "YOUTUBE_API_KEY", "\"${config("YOUTUBE_API_KEY")}\"")
        buildConfigField("String", "CHANNEL_ID", "\"${config("CHANNEL_ID")}\"")
        buildConfigField("String", "PLAYLIST_ID", "\"${config("PLAYLIST_ID")}\"")
        // Bilim akışı backend adresi; isteğe bağlı (tanımlı değilse Akış ekranı uyarı gösterir).
        buildConfigField("String", "FEED_API_BASE_URL", "\"${optionalConfig("FEED_API_BASE_URL") ?: ""}\"")
        // Anlık bildirim servisi (UnifiedPush kayıtları); boşsa FEED_API_BASE_URL kullanılır.
        buildConfigField("String", "PUSH_API_BASE_URL", "\"${optionalConfig("PUSH_API_BASE_URL") ?: ""}\"")
        // Play (FCM) konu adlarının öneki: sürümde boş, test sürümünde "test-" (aşağıda debug).
        buildConfigField("String", "FCM_TOPIC_PREFIX", "\"\"")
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
    flavorDimensions += "distribution"
    productFlavors {
        create("play") {
            dimension = "distribution"
        }
        create("fdroid") {
            dimension = "distribution"
            // F-Droid sürümü kendi paket adını kullanır. Play'de paket adı değiştirilemediği için
            // Play sürümü com.teyyihan.gelecekbilimde olarak kalır.
            applicationId = "com.gelecekbilimde"
            versionNameSuffix = "-fdroid"
        }
    }
    buildTypes {
        // Test sürümü "GB Test" adıyla görünür. F-Droid test APK'sı ayrıca .test paketiyle asıl
        // uygulamanın yanına kurulur (aşağıdaki androidComponents). Play debug, google-services.json
        // paket adına bağlı olduğu için paket adını değiştirmez.
        debug {
            versionNameSuffix = "-test"
            manifestPlaceholders["appLabel"] = "GB Test"
            // Test sürümü bildirimleri test sunucusundan alır (backend'deki push-worker, test dalı):
            // F-Droid kaydı test sunucusuna gider, Play ise "test-" önekli FCM konularına abone olur.
            // Böylece denemeler gerçek kullanıcılara bildirim göndermez, test bildirimleri de canlı
            // uygulamaya gelmez.
            buildConfigField("String", "PUSH_API_BASE_URL", "\"https://gelecekbilimde-push-test.bilimdegelecek.workers.dev\"")
            buildConfigField("String", "FCM_TOPIC_PREFIX", "\"test-\"")
        }
        release {
            // R8: kullanılmayan kod/kaynak atılır, kod optimize edilir ve karartılır (Play Console'daki
            // "DEX kodu optimizasyonu" ve "kod karartma" ölçütleri). Kurallar: proguard-rules.pro
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (releaseStoreFile != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        // E2E testlerinin R8'den geçmiş uygulamada da koşması için: debug gibi imzalanır, ama sürümle
        // aynı R8 kurallarıyla küçültülür. CI'da -PtestBuildType=r8test ile seçilir.
        create("r8test") {
            initWith(getByName("debug"))
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "proguard-r8test.pro"
            )
            matchingFallbacks += listOf("debug")
            versionNameSuffix = "-r8test"
        }
    }
    testBuildType = providers.gradleProperty("testBuildType").getOrElse("debug")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // NewPipeExtractor java.time / java.nio kullanıyor.
        isCoreLibraryDesugaringEnabled = true
    }
    kotlinOptions {
        jvmTarget = "17"
    }

}
androidComponents {
    // r8test yalnızca CI'da API 34 emülatöründe koşar. minSdk 34 ile çekirdek kitaplık desugaring'i
    // (j$.*) devreye girmez: R8'li uygulamayla test APK'sı aynı süreçte j$ sınıflarının iki ayrı
    // küçültülmüş kopyasını taşıyınca test APK'sınınki uygulamanınkini gölgeliyor ve uygulama
    // açılışta NoSuchMethodError ile çöküyordu (yalnızca test düzeneğinin sorunu; sürüm APK'sında
    // tek kopya var). R8 kuralları aynı kaldığı için asıl denetlenen şey değişmiyor.
    beforeVariants(selector().withBuildType("r8test")) { variantBuilder ->
        variantBuilder.minSdk = 34
    }
    onVariants(selector().withBuildType("debug").withFlavor("distribution" to "fdroid")) { variant ->
        variant.applicationId.set("com.gelecekbilimde.test")
    }
}

dependencies {

    // Yazıların kaynakçası sitedeki sayfadan okunur (REST yanıtında yok)
    implementation("org.jsoup:jsoup:1.18.3")

    // Testler: uçtan uca ekran testleri (UI Automator) ve kaynak testleri
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")

    // Kotlin
    implementation(libs.kotlin.stdlib)
    implementation(libs.core.ktx)
    implementation(libs.appcompat)
    // enableEdgeToEdge() (uçtan uca ekran; Play önerisi)
    implementation(libs.activity)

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
    // Yedekleme JsonParser.parseString kullanıyor (Gson 2.8.6+); sürüm açıkça belirlenir.
    implementation(libs.gson)
    implementation(libs.logging.interceptor)

    // Navigation
    implementation(libs.navigation)
    implementation(libs.navigation.ui)

    // Glide
    implementation(libs.glide)
    ksp(libs.ksp)


    // Firebase / Google Play – yalnızca play sürümünde
    "playImplementation"(platform(libs.firebase.bom))
    "playImplementation"(libs.firebase.messaging)
    "playImplementation"(libs.app.update.ktx)
    // implementation(libs.user.messaging.platform)

    // UnifiedPush (Sunup, ntfy, NextPush…) – yalnızca fdroid sürümünde
    // Oynatıcı (podcast, arka planda / kilit ekranında çalma; F-Droid'de videolar da): LibreTube ile aynı Media3
    val media3 = "1.11.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-session:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")
    // F-Droid: YouTube akışlarını LibreTube'un kullandığı NewPipeExtractor ile çözüp Media3'te oynatır.
    "fdroidImplementation"("com.github.libre-tube:NewPipeExtractor:894ae97")
    // NewPipeExtractor tam protobuf-java kullanıyor; başka bağımlılıkların getirdiği protobuf-javalite ile
    // aynı sınıflar çakışıyor. Tam sürüm lite koduyla da çalıştığı için yalnızca o (aynı sürümde) kalsın.
    "fdroidImplementation"("com.google.protobuf:protobuf-java:4.35.1")

    "fdroidImplementation"(libs.unifiedpush.connector)
    // Sunucusuz bildirim kipi: periyodik YouTube RSS / Kick kontrolü
    // F-Droid: sunucusuz bildirim denetimi; tüm sürümler: arXiv yeni yayın bildirimleri.
    implementation(libs.androidx.work.runtime)


    //Video Player
    implementation("com.pierfrancescosoffritti.androidyoutubeplayer:core:13.1.0")

    // Haberleri kullanıcının kendi tarayıcısıyla uygulama içinde açmak için (Custom Tabs)
    implementation("androidx.browser:browser:1.8.0")

}

// F-Droid: protobuf-javalite yerine protobuf-java (bkz. NewPipeExtractor bağımlılığı).
configurations.matching { it.name.startsWith("fdroid") }.configureEach {
    exclude(group = "com.google.protobuf", module = "protobuf-javalite")
}
