-keepattributes *Annotation*, InnerClasses
-dontwarn kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class dev.sourovstore.moviehouse.**$$serializer { *; }
-keepclassmembers class dev.sourovstore.moviehouse.** { *** Companion; }

# --- MovieHouse hardening -----------------------------------------------
# R8 already renames and shrinks everything; these lines only keep what
# reflection genuinely needs, and strip the log lines out of the shipped app
# so a plugged-in phone cannot be used to read what the app is doing.
-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
    public static *** i(...);
}
# Serializers for the account / admin / update models.
-keepclassmembers @kotlinx.serialization.Serializable class dev.sourovstore.moviehouse.** {
    *** Companion;
    *** serializer(...);
}
# Kotlin metadata is not needed at runtime and makes reverse engineering easier.
-renamesourcefileattribute SourceFile
-keepattributes SourceFile,LineNumberTable

# FFmpeg audio fallback (media3-decoder-ffmpeg AAR): DefaultRenderersFactory loads it by reflection.
-keep class androidx.media3.decoder.ffmpeg.** { *; }
