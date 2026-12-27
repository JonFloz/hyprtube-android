# HyprTube ProGuard / R8 rules

# NewPipeExtractor + Rhino JS engine (for YouTube signature / n-param deciphering)
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.**
-dontwarn org.schabi.newpipe.**
-keep class org.schabi.newpipe.extractor.** { *; }

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.jon.hyprtube.model.**$$serializer { *; }
-keepclassmembers class dev.jon.hyprtube.model.** {
    *** Companion;
}
-keepclasseswithmembers class dev.jon.hyprtube.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.jon.hyprtube.ui.search.RecommendationFeed** { *; }
-keep,includedescriptorclasses class dev.jon.hyprtube.update.**$$serializer { *; }
-keepclassmembers class dev.jon.hyprtube.update.** {
    *** Companion;
}
-keepclasseswithmembers class dev.jon.hyprtube.update.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# JNI native encoder & WorkManager worker
-keepclasseswithmembernames class dev.jon.hyprtube.download.LameEncoder {
    native <methods>;
}
-keep class dev.jon.hyprtube.download.MediaDownloadWorker { *; }

# OkHttp / Conscrypt / JSR305 optional warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn com.grack.nanojson.**
-dontwarn org.jsoup.**
