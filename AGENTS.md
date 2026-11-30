# Geliştirme kuralları (insanlar ve yapay zekâ ajanları için)

## Testler

- Uçtan uca ekran testleri `app/src/androidTest/` altında (`ScreensE2ETest`, `ResourcesTest`).
  Her pull request'te **E2E Tests** iş akışı bunları Android emülatöründe (API 23 ve 34) çalıştırır.
- **Bir hata düzeltilirken testler değiştirilmez, gevşetilmez, atlanmaz ya da silinmez.**
  Test düşüyorsa sorun uygulama kodundadır ve orada düzeltilir.
- Test yalnızca davranış bilerek değiştirildiğinde (yeni tasarım, kaldırılan özellik) güncellenir;
  bu durumda PR açıklamasında hangi testin neden değiştiğini yaz.
- Yeni bir ekran ya da önemli bir akış eklerken `ScreensE2ETest`'e onun testini de ekle.
- Hata düzeltirken önce hatayı yakalayan bir test ekle (düzeltmeden önce düşmeli), sonra kodu düzelt.

## Sürümler

- E2E testleri geçmeyen bir commit'ten sürüm (tag) oluşturulmaz.
- Kullanıcıları sık güncellemeyle yormamak için değişiklikler biriktirilip birlikte yayımlanır;
  ara sürüm yalnızca çökme gibi acil hatalar için çıkar.
