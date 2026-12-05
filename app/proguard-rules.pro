# Keep kotlinx.serialization generated serializers & data models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.owocalendar.app.**$$serializer { *; }
-keepclassmembers class com.owocalendar.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.owocalendar.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
