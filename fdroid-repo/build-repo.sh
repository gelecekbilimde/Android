#!/usr/bin/env bash
# Gelecek Bilimde F-Droid deposunu üretir (fdroidserver ile).
#
# Gerekli ortam değişkenleri:
#   APK_PATH          İmzalı fdroid release APK'sı
#   KEYSTORE          Depo imza anahtarı (PKCS12)
#   KEYSTORE_PASSWORD Anahtar parolası
#   KEY_ALIAS         Anahtar adı (varsayılan: gelecekbilimde)
#   REPO_URL          Deponun herkese açık adresi (…/fdroid/repo ile bitmeli)
#   OUTPUT_DIR        Yayınlanacak site klasörü (varsayılan: public)
# İsteğe bağlı:
#   PREVIOUS_REPO_URL Önceki sürümlerin APK'larını korumak için yayındaki depo adresi
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APK_PATH="$(realpath "$APK_PATH")"
KEYSTORE="$(realpath "$KEYSTORE")"
KEY_ALIAS="${KEY_ALIAS:-gelecekbilimde}"
OUTPUT_DIR="$(realpath -m "${OUTPUT_DIR:-public}")"
APP_ID="com.gelecekbilimde"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

cd "$WORK"
mkdir -p repo/icons metadata
cp "$ROOT/fdroid-repo/icon.png" icon.png
cp "$ROOT/fdroid-repo/icon.png" repo/icons/icon.png
cp "$ROOT/fdroid-repo/metadata/$APP_ID.yml" metadata/
# Açıklama, değişiklik notları ve ekran görüntüleri (fastlane biçimi)
mkdir -p "metadata/$APP_ID"
cp -r "$ROOT/fastlane/metadata/android/." "metadata/$APP_ID/"
# Droid-ify gibi bazı istemciler ekran görüntülerini yalnızca en-US/en klasöründen okur
# (açıklamada başka dile düşebilirken). Türkçe içeriği en-US olarak da yayınla ki
# her istemcide ekran görüntüleri görünsün; metinler yine Türkçe kalır.
if [ -d "metadata/$APP_ID/tr" ] && [ ! -d "metadata/$APP_ID/en-US" ]; then
  cp -r "metadata/$APP_ID/tr" "metadata/$APP_ID/en-US"
fi

# Ekran görüntüsü dosya adlarına içerik özeti ekle (01.jpg -> 01-1a2b3c4d.jpg). Droid-ify gibi
# istemciler görselleri adresine göre önbelleğe alıyor; aynı adla yeni görüntü konunca eskisini
# göstermeye devam ediyordu. Sıra korunur (dosya adının başı aynı kalır).
for dir in "metadata/$APP_ID"/*/images/*Screenshots; do
  [ -d "$dir" ] || continue
  for f in "$dir"/*; do
    [ -f "$f" ] || continue
    base=$(basename "$f"); stem="${base%.*}"; ext="${base##*.}"
    hash=$(sha256sum "$f" | cut -c1-8)
    mv "$f" "$dir/${stem}-${hash}.${ext}"
  done
done

# Daha önce yayınlanmış APK'ları koru (kullanıcılar eski sürüme dönebilsin, güncelleme geçmişi kalsın).
if [ -n "${PREVIOUS_REPO_URL:-}" ]; then
  if curl -fsSL "$PREVIOUS_REPO_URL/index-v1.json" -o previous-index.json; then
    python3 - "$PREVIOUS_REPO_URL" "$APP_ID" <<'PY'
import json, sys, urllib.request, os
base = sys.argv[1].rstrip('/')
index = json.load(open('previous-index.json'))
# Yalnızca güncel paket adının APK'ları (eski com.teyyihan.gelecekbilimde F-Droid'de artık yayınlanmıyor).
for package_name, packages in index.get('packages', {}).items():
    if package_name != sys.argv[2]:
        continue
    for package in packages:
        name = package['apkName']
        target = os.path.join('repo', name)
        if not os.path.exists(target):
            print('keeping', name)
            urllib.request.urlretrieve(f'{base}/{name}', target)
PY
  else
    echo "No previous repo found at $PREVIOUS_REPO_URL (first release?)"
  fi
fi

VERSION_CODE="$(python3 - "$APK_PATH" <<'PY'
import sys
from androguard.core.apk import APK
print(APK(sys.argv[1]).get_androidversion_code())
PY
)"
cp "$APK_PATH" "repo/${APP_ID}_${VERSION_CODE}.apk"

DNAME="CN=Gelecek Bilimde, O=Gelecek Bilimde, C=TR"
cat > config.yml <<YML
repo_url: ${REPO_URL}
repo_name: Gelecek Bilimde
repo_icon: icon.png
repo_description: >-
  Gelecek Bilimde'nin resmi F-Droid deposu. Google servisleri olmadan çalışan
  Gelecek Bilimde uygulaması: makaleler, videolar, Bilim Akışı ve yeni video / canlı yayın bildirimleri.
archive_older: 0
# Depo android-new'den Android'e taşındı; eski adres gelecekbilimde/android-new deposunda ayna olarak
# yayımlanıyor. İstemciler iki adresi de bilir, biri erişilemezse diğerini kullanır.
# fdroid, ayna adreslerinin /repo olmadan, "fdroid" ile bitmesini istiyor.
mirrors:
  - ${REPO_URL%/repo}
  - ${MIRROR_URL:-https://gelecekbilimde.github.io/android-new/fdroid}
keystore: ${KEYSTORE}
repo_keyalias: ${KEY_ALIAS}
keystorepass: ${KEYSTORE_PASSWORD}
keypass: ${KEYSTORE_PASSWORD}
keydname: "${DNAME}"
YML
chmod 600 config.yml

fdroid update --pretty --use-date-from-apk

# Yalnızca repo/ klasörü yayınlanır; config.yml ve anahtar asla yayınlanmaz.
rm -rf "$OUTPUT_DIR"
mkdir -p "$OUTPUT_DIR/fdroid"
cp -r repo "$OUTPUT_DIR/fdroid/repo"

FINGERPRINT="$(keytool -list -v -keystore "$KEYSTORE" -storepass "$KEYSTORE_PASSWORD" -alias "$KEY_ALIAS" \
  | sed -n 's/.*SHA256: *//p' | head -n1 | tr -d ':' | tr '[:lower:]' '[:upper:]')"
ADD_URL="${REPO_URL}?fingerprint=${FINGERPRINT}"
echo "$FINGERPRINT" > "$OUTPUT_DIR/fdroid/fingerprint.txt"

cat > "$OUTPUT_DIR/index.html" <<HTML
<!DOCTYPE html>
<html lang="tr">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Gelecek Bilimde – F-Droid deposu</title>
<style>
  body { font-family: system-ui, sans-serif; max-width: 640px; margin: 40px auto; padding: 0 20px; line-height: 1.6; color: #1d1d1f; }
  h1 { color: #096882; }
  a.button { display: inline-block; background: #00B73B; color: #fff; padding: 12px 20px; border-radius: 8px; text-decoration: none; font-weight: 600; }
  code { background: #f2f2f2; padding: 2px 6px; border-radius: 4px; word-break: break-all; }
</style>
</head>
<body>
<h1>Gelecek Bilimde F-Droid deposu</h1>
<p>Google servisleri olmadan çalışan Gelecek Bilimde uygulaması: makaleler, videolar, Bilim Akışı ve yeni video / Kick canlı yayın bildirimleri. Ek bir uygulama gerekmez.</p>
<p><small>Google Play sürümü kuruluysa önce onu kaldırın (aynı uygulama, farklı imza).</small></p>
<ol>
  <li>Telefonunuzda <a href="https://f-droid.org">F-Droid</a> (veya Droid-ify, Neo Store) kurulu olsun.</li>
  <li>Aşağıdaki düğmeye telefondan dokunun; F-Droid depoyu eklemeyi önerecek.</li>
</ol>
<p><a class="button" href="${ADD_URL}">Depoyu F-Droid'e ekle</a></p>
<p>Elle eklemek için adres:<br><code>${REPO_URL}</code></p>
<p>Parmak izi (SHA-256):<br><code>${FINGERPRINT}</code></p>
<hr>
<p lang="en"><small>Official F-Droid repository of Gelecek Bilimde. Open this page on your phone and tap the button to add the repo to F-Droid.</small></p>
</body>
</html>
HTML

echo "Repo built in $OUTPUT_DIR"
echo "Add URL: $ADD_URL"
