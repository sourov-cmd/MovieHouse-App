# Same serialization keep rules the phone app has always shipped (app/proguard-rules.pro),
# carried by the shared module so every app that uses it (phone, TV) gets them.
-keepattributes *Annotation*, InnerClasses
-dontwarn kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class dev.sourovstore.moviehouse.**$$serializer { *; }
-keepclassmembers class dev.sourovstore.moviehouse.** { *** Companion; }
-keepclassmembers @kotlinx.serialization.Serializable class dev.sourovstore.moviehouse.** {
    *** Companion;
    *** serializer(...);
}
