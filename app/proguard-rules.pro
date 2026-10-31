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

# সব ক্লাস রুট প্যাকেজে সরিয়ে দেওয়া — ডিকম্পাইল করলে প্যাকেজ-কাঠামো থেকে কিছু বোঝা যায় না (round 1)।
-repackageclasses ''
-allowaccessmodification

# Honeypot / canary (round 1): এই ডিকয় ক্লাসটা আসল কোড কখনো ডাকে না, কিন্তু R8 যেন
# মুছে না ফেলে তাই রাখা — রিভার্স ইঞ্জিনিয়ার এটা "আসল" ভেবে ট্রাই করলেই সার্ভার তার IP ব্লক করে।
-keep class dev.sourovstore.moviehouse.compat.MediaPreviewCompat { *; }

# FFmpeg audio fallback (media3-decoder-ffmpeg AAR): DefaultRenderersFactory loads it by reflection.
-keep class androidx.media3.decoder.ffmpeg.** { *; }
