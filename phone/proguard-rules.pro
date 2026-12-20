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

# The touch screens save their page stack as JSON (Nav.saver): keep those serializers too.
-keepclassmembers class app.aurora.touch.** {
    *** Companion;
}
-keepclasseswithmembers class app.aurora.touch.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.aurora.touch.**$$serializer { *; }

# kotlinx-datetime names java.time.zone.ZoneRulesProvider only in a time zone's toString, which
# the app never calls. Android has no public class of that name, so R8 must not stop on it.
-dontwarn java.time.zone.ZoneRulesProvider
