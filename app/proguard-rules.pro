# Keep Kotlin Serialization generated serializers and domain models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.glasscanvas.app.domain.model.**$$serializer { *; }
-keepclassmembers class com.glasscanvas.app.domain.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.glasscanvas.app.domain.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room 3 generated implementations
-keep class * extends androidx.room3.RoomDatabase
-keep @androidx.room3.Entity class *
-keep class com.glasscanvas.app.data.db.** { *; }

# Keep Shizuku reflection entry points
-keep class rikka.shizuku.Shizuku {
    private static rikka.shizuku.ShizukuRemoteProcess newProcess(java.lang.String[], java.lang.String[], java.lang.String);
}
-keep class rikka.shizuku.ShizukuRemoteProcess { *; }
