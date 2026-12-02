# R8 kuralları. Sürüm derlemesi küçültülür, optimize edilir ve karartılır (build.gradle.kts > release).
# Kitaplıkların çoğu (Room, Hilt, Media3, Glide, WorkManager, Firebase, OkHttp, Retrofit…) kendi
# kurallarını getirir; burada yalnızca yansımayla (reflection) erişilen kendi sınıflarımız ve kuralı
# eksik kitaplıklar var. Bir şey bozulursa ilk bakılacak yer burası.

# Çökme kayıtlarında satır numaraları kalsın (mapping.txt ile çözülür; Play'e AAB ile birlikte gider).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# ---------- Gson ----------
# Gson alanlara adlarıyla erişir ve bu adlar kalıcı veride anahtar olarak durur: yedek dosyası,
# okuma listesi, indirilen yayın bilgileri, Room dönüştürücüleri, REST yanıtları. Adlar
# karartılırsa eski kayıtlar okunamaz, sunucu yanıtları boş gelir.
-keep class org.gelecekbilimde.data.model.** { *; }
-keep class org.gelecekbilimde.data.entity.** { *; }
-keep class org.gelecekbilimde.data.feed.** { *; }
# Enum'lar adlarıyla yazılır.
-keepclassmembers enum org.gelecekbilimde.** { <fields>; }
# @Keep olan sınıflar (ör. InterestModel.Saved) androidx.annotation kurallarıyla zaten korunur.

# TypeToken alt sınıflarının genel tür bilgisi (List<String> vb.) R8 tam kipte silinmesin.
-keep class com.google.gson.reflect.TypeToken { *; }
-keep,allowobfuscation,allowshrinking class * extends com.google.gson.reflect.TypeToken
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-dontwarn sun.misc.**

# ---------- Retrofit ----------
# Retrofit 2.9 kurallarına ek: suspend fonksiyonların dönüş türleri R8 tam kipte kaybolmasın.
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface <1>
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn javax.annotation.**
-dontwarn retrofit2.KotlinExtensions*
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ---------- NewPipeExtractor (yalnızca F-Droid; LibreTube'un kurallarıyla aynı) ----------
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-keep class org.schabi.newpipe.extractor.timeago.patterns.** { *; }
-keep class org.schabi.newpipe.extractor.services.youtube.protos.** { *; }
-keep class * extends com.google.protobuf.GeneratedMessage { *; }
-keep class * extends com.google.protobuf.GeneratedMessageV3 { *; }
-dontwarn org.mozilla.javascript.tools.**
-dontwarn javax.script.**
-dontwarn java.beans.**
-dontwarn jdk.dynalink.**
-dontwarn com.google.protobuf.**
