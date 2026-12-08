# kotlinx.serialization keeps generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class app.ethan.silo.** {
    *** Companion;
}
-keepclasseswithmembers class app.ethan.silo.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.ethan.silo.**$$serializer { *; }

# libass: native code calls back into these classes by name.
-keep class io.github.peerless2012.ass.** { *; }
