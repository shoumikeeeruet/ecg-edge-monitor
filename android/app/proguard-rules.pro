# kotlinx.serialization: keep generated serializers for navigation routes.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.rongon.ecgmonitor.**$$serializer { *; }
-keepclassmembers class com.rongon.ecgmonitor.** { *** Companion; }
-keepclasseswithmembers class com.rongon.ecgmonitor.** { kotlinx.serialization.KSerializer serializer(...); }

# Strip verbose logs from release builds (no personal data in logs).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
