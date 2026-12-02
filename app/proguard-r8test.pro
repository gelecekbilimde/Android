# Yalnızca E2E test derlemesi (r8test) için. Testler uygulamanın kendi sınıflarını doğrudan
# kullanıyor (ReadingList, ArxivFields, RssParser…); R8 bunları silmesin ama yine karartsın.
# Böylece Gson/yansıma kurallarının (proguard-rules.pro) eksikliği testlerde ortaya çıkar.
-keep,allowobfuscation class org.gelecekbilimde.** { *; }
# Test kitaplıklarının (androidx.test) uygulamayla paylaştığı sınıflar.
-keep class androidx.tracing.** { *; }
-keep class androidx.lifecycle.** { *; }
-keep class androidx.core.app.** { *; }
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
