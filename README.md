# Gelecek Bilimde Android

Gelecek Bilimde'nin Android uygulaması. Makaleleri gelecekbilimde.net'in WordPress API'sinden, videoları YouTube Data API'den çeker; yeni içerik bildirimleri Google Play sürümünde Firebase Cloud Messaging, F-Droid sürümünde UnifiedPush ile gelir.

## Teknolojiler

- Kotlin, MVVM
- Hilt (bağımlılık enjeksiyonu)
- Retrofit (HTTP), Room (yerel veritabanı), Coroutines
- ViewBinding, Jetpack Navigation
- Firebase: Analytics, Remote Config, Crashlytics, In-App Messaging, Cloud Messaging (yalnızca `play` sürümü)
- UnifiedPush connector (yalnızca `fdroid` sürümü)

## Kurulum

### 1. Uygulama yapılandırması

Örnek dosyayı kopyalayıp değerleri doldurun:

```bash
cp config/gelecekbilimde-config.properties.example config/gelecekbilimde-config.properties
```

| Anahtar | Açıklama |
| --- | --- |
| `BASE_URL` | WordPress sitesinin kök adresi, sonunda `/` ile (ör. `https://gelecekbilimde.net/`) |
| `YOUTUBE_API` | YouTube Data API kök adresi (`https://www.googleapis.com/youtube`) |
| `YOUTUBE_API_KEY` | Google Cloud Console'dan alınan, Android uygulamasıyla kısıtlanmış API anahtarı |
| `CHANNEL_ID` | YouTube kanal kimliği |
| `PLAYLIST_ID` | Videoların çekileceği oynatma listesi kimliği |

`config/gelecekbilimde-config.properties` git'e eklenmez. Dosya yoksa aynı isimli ortam değişkenleri kullanılır; CI'da bu yöntem tercih edilmelidir.

### 2. Firebase

Firebase Console'dan `google-services.json` dosyasını indirip `app/` klasörüne koyun. Bu dosya da repoya eklenmemelidir.

### 3. Build

Uygulamanın iki sürümü (product flavor) vardır:

| Sürüm | Bildirimler | Google bileşenleri | Komut |
| --- | --- | --- | --- |
| `play` | Firebase Cloud Messaging | Firebase (Analytics, Crashlytics, Remote Config, In-App Messaging, FCM) | `./gradlew assemblePlayDebug` |
| `fdroid` | [UnifiedPush](https://unifiedpush.org) (Sunup, ntfy, NextPush…) | Yok – `google-services.json` gerekmez | `./gradlew assembleFdroidDebug` |

Ortak kod `app/src/main`, sürüme özel kod `app/src/play` ve `app/src/fdroid` altındadır. Bildirim tercihleri (`NotificationPreferences`) ortaktır; konu aboneliğini her sürümdeki `PushProvider` yapar.

## F-Droid sürümü ve UnifiedPush

- Kullanıcı bildirimleri açınca uygulama cihazdaki UnifiedPush dağıtıcısına kaydolur (birden fazlaysa sorar, hiç yoksa Sunup'u kurmayı önerir).
- Dağıtıcının verdiği uç nokta ve Web Push anahtarları backend'e (`FEED_API_BASE_URL` + `api/v1/push/unifiedpush`) konu tercihleriyle kaydedilir. Backend, YouTube/Kick bildirimlerini FCM'e ek olarak bu uç noktalara şifreli Web Push (RFC 8291 + VAPID) ile gönderir.
- Bu yüzden F-Droid sürümünde **`FEED_API_BASE_URL` tanımlı olmalıdır**.
- Mağaza metinleri ve ekran görüntüleri `fastlane/metadata/android` altında (F-Droid bunları otomatik okur). F-Droid'e gönderilecek tarif taslağı: `docs/fdroid/com.teyyihan.gelecekbilimde.yml`.

## Release imzası

Release build, `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS` ve `RELEASE_KEY_PASSWORD` değerleri config dosyasında veya ortam değişkenlerinde tanımlıysa bu anahtarla imzalanır. Tanımlı değilse imzasız üretilir; Android Studio'daki **Build > Generate Signed App Bundle** ile imzalanabilir. Anahtar dosyası (`.jks`) asla repoya eklenmez.

## CI

Her Pull Request'te GitHub Actions yer tutucu değerlerle önce `fdroid` (google-services.json olmadan, APK'da Firebase/Play Services sınıfı olmadığı da kontrol edilir), sonra `play` debug build alır (`.github/workflows/pull-request-checker.yml`).
