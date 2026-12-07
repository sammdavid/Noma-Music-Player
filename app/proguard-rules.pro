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

