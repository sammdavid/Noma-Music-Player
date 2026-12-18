# NOMA ProGuard / R8 Rules

# Keep Kotlinx Serialization models & generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.noma.NomaScreen** { *; }
-keep,includedescriptorclasses class com.example.noma.audio.eq.** { *; }

# Keep TagLib JNI classes & native callbacks
-keep class io.github.kyant0.taglib.** { *; }
-keep class com.kyant.taglib.** { *; }
-keepclassmembers class * {
    native <methods>;
}

# Keep Media3 & Navigation3 reflection targets
-keep class androidx.media3.** { *; }

# youtubedl-android unpacks its Python runtime via commons-compress, which instantiates
# archive extra-field classes reflectively (without these keeps R8 strips their constructors).
-keep class com.yausername.youtubedl_android.** { *; }
-keep class com.yausername.youtubedl_common.** { *; }
-keep class com.yausername.ffmpeg.** { *; }
-keep class org.apache.commons.compress.** { *; }
-keep class org.apache.commons.io.** { *; }
-dontwarn org.apache.commons.compress.**
-dontwarn com.fasterxml.jackson.**

