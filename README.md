# Gelecek Bilimde Android

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=com.teyyihan.gelecekbilimde"><img alt="Google Play'den alın" src="https://play.google.com/intl/en_us/badges/static/images/badges/tr_badge_web_generic.png" height="73" align="middle"></a>
  <a href="https://gelecekbilimde.github.io/Android/"><img alt="F-Droid deposundan edinin" src="https://f-droid.org/badge/get-it-on-tr.png" height="83" align="middle"></a>
</p>

<p align="center"><small>F-Droid sürümü Google servisleri olmadan çalışır ve kendi F-Droid depomuzdan dağıtılır: <code>https://gelecekbilimde.github.io/Android/fdroid/repo</code></small></p>


Gelecek Bilimde'nin Android uygulaması. Makaleleri gelecekbilimde.net'in WordPress API'sinden, videoları YouTube Data API'den çeker; yeni içerik bildirimleri Google Play sürümünde Firebase Cloud Messaging ile gelir. F-Droid sürümü Google servisleri kullanmaz: sunucu yokken yeni video ve Kick canlı yayınlarını kendisi kontrol eder, sunucu tanımlıysa UnifiedPush (Sunup, ntfy, NextPush) kullanır.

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
- **Backend adresi yoksa** (`FEED_API_BASE_URL` boş) uygulama sunucusuz çalışır:
  - Bilim Akışı kaynakların RSS/Atom akışlarından cihazda oluşturulur (`data/rss`, kaynak listesi backend ile aynı).
  - `YOUTUBE_API_KEY` yoksa veya çalışmazsa Videolar sekmesi kanalın RSS akışını kullanır (son ~15 video).
  - F-Droid sürümünde bildirimler `UpdateCheckWorker` ile ~15 dakikada bir YouTube RSS ve Kick kontrol edilerek gösterilir (UnifiedPush/dağıtıcı gerekmez).
- Mağaza metinleri ve ekran görüntüleri `fastlane/metadata/android` altında (F-Droid bunları otomatik okur). F-Droid'e gönderilecek tarif taslağı: `docs/fdroid/com.gelecekbilimde.yml`.

## Kendi F-Droid depomuz

F-Droid.org'a kabul beklenmeden uygulama kendi depomuzdan dağıtılır: `https://gelecekbilimde.github.io/Android/fdroid/repo`
(bilgi sayfası: `https://gelecekbilimde.github.io/Android/`).

Depo daha önce `android-new` adını taşıyordu. Eski adres (`https://gelecekbilimde.github.io/android-new/fdroid/repo`), [gelecekbilimde/android-new](https://github.com/gelecekbilimde/android-new) deposunda 5 dakikada bir güncellenen bir ayna olarak çalışmaya devam ediyor; depoyu eski adresle eklemiş olanlar güncelleme almayı sürdürür.

- `.github/workflows/fdroid-repo.yml`: `v*` tag'i atıldığında (ör. `v2.3.0`) fdroid sürümünü derler, imzalar, [fdroidserver](https://f-droid.org/docs/Setup_an_F-Droid_App_Repo/) ile depoyu üretir ve GitHub Pages'te yayınlar. Önceki sürümlerin APK'ları korunur.
- Pull request'lerde aynı işlem geçici bir anahtarla denenir, yayınlanmaz.
- Depo ayarları ve uygulama bilgileri: `fdroid-repo/` (açıklama/ekran görüntüleri `fastlane/metadata/android`).
- **Yeni sürüm:** `app/build.gradle.kts` içinde `versionCode`/`versionName`'i artırın, `fastlane/metadata/android/*/changelogs/<versionCode>.txt` ekleyin, merge edin, `vX.Y.Z` tag'i atın.

Gerekli ayarlar (bir kez):

| Tür | Ad | Açıklama |
| --- | --- | --- |
| Secret | `FDROID_KEYSTORE_BASE64` | PKCS12 imza anahtarı (base64). **Kaybedilirse kullanıcılar güncelleme alamaz – yedekleyin.** |
| Secret | `FDROID_KEYSTORE_PASSWORD` | Anahtar parolası |
| Secret | `YOUTUBE_API_KEY` | Videolar sekmesi için |
| Variable | `FEED_API_BASE_URL` | Backend adresi (Bilim Akışı ve UnifiedPush bildirimleri) |
| Pages | Settings → Pages → Source: **GitHub Actions** | |

Anahtar üretmek için (anahtar adı `gelecekbilimde` olmalı):

```bash
keytool -genkeypair -keystore fdroid.p12 -storetype PKCS12 -alias gelecekbilimde \
  -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Gelecek Bilimde, O=Gelecek Bilimde, C=TR"
base64 -w0 fdroid.p12   # çıktı FDROID_KEYSTORE_BASE64 secret'ına
```

## Release imzası

Release build, `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS` ve `RELEASE_KEY_PASSWORD` değerleri config dosyasında veya ortam değişkenlerinde tanımlıysa bu anahtarla imzalanır. Tanımlı değilse imzasız üretilir; Android Studio'daki **Build > Generate Signed App Bundle** ile imzalanabilir. Anahtar dosyası (`.jks`) asla repoya eklenmez.

## CI

Her Pull Request'te GitHub Actions yer tutucu değerlerle önce `fdroid` (google-services.json olmadan, APK'da Firebase/Play Services sınıfı olmadığı da kontrol edilir), sonra `play` debug build alır (`.github/workflows/pull-request-checker.yml`).

## Lisans

Copyright (C) 2024–2026 Gelecek Bilimde ve katkıda bulunanlar

Bu program özgür yazılımdır: Özgür Yazılım Vakfı tarafından yayımlanan GNU Genel Kamu Lisansı'nın 3. sürümü ya da (tercihinize bağlı olarak) daha sonraki herhangi bir sürümünün koşulları altında yeniden dağıtabilir ve/veya değiştirebilirsiniz.

Bu program faydalı olması umuduyla dağıtılmaktadır, ancak HİÇBİR GARANTİ VERİLMEMEKTEDİR; SATILABİLİRLİK veya BELİRLİ BİR AMACA UYGUNLUK zımni garantisi dahi yoktur. Ayrıntılar için GNU Genel Kamu Lisansı'na bakın. Lisansın tam metni [LICENSE](LICENSE) dosyasındadır.

> This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.
>
> This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more details.
>
> You should have received a copy of the GNU General Public License along with this program. If not, see <https://www.gnu.org/licenses/>.

SPDX-License-Identifier: GPL-3.0-or-later
