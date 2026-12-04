# Keep kotlinx.serialization generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.autopulse.obd.**$$serializer { *; }
-keepclassmembers class com.autopulse.obd.** {
    *** Companion;
}
-keepclasseswithmembers class com.autopulse.obd.** {
    kotlinx.serialization.KSerializer serializer(...);
}
