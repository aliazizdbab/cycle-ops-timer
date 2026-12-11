# Keep kotlinx.serialization serializers and models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.aliazizdbab.cycleopstimer.model.**$$serializer { *; }
-keepclassmembers class com.aliazizdbab.cycleopstimer.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.aliazizdbab.cycleopstimer.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.aliazizdbab.cycleopstimer.update.**$$serializer { *; }
-keepclassmembers class com.aliazizdbab.cycleopstimer.update.** {
    *** Companion;
}
-keepclasseswithmembers class com.aliazizdbab.cycleopstimer.update.** {
    kotlinx.serialization.KSerializer serializer(...);
}
