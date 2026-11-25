# Keep kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class ai.ritav.agiagent.domain.**$$serializer { *; }
-keepclassmembers class ai.ritav.agiagent.domain.** {
    *** Companion;
}
-keepclasseswithmembers class ai.ritav.agiagent.domain.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep JNI class/method names used by the llama.cpp native bridge.
-keep class com.tensai.llamakt.** { *; }
