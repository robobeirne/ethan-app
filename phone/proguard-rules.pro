# kotlinx.serialization keeps generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class app.aurora.silo.** {
    *** Companion;
}
-keepclasseswithmembers class app.aurora.silo.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.aurora.silo.**$$serializer { *; }

# libass: native code calls back into these classes by name.
-keep class io.github.peerless2012.ass.** { *; }
