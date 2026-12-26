# ZXing barcode scanner (QR import) — keep CaptureActivity & decoding classes
# so R8 doesn't strip them from release builds.
-keep class com.journeyapps.barcodescanner.** { *; }
-keep class com.google.zxing.** { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep <methods>;
}
-dontwarn com.google.zxing.**

# ---- R8 Full Mode safety keeps ----

# Room: entities, DAOs, database and generated _Impl classes are referenced
# reflectively by the compiler-generated implementation.
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-keep class **_Impl { *; }
-keepclassmembers @androidx.room.Entity class * {
    <init>(...);
    <fields>;
}
-dontwarn androidx.room.paging.**

# App data/domain models (entities, POJOs, QR/backup payloads, grading models).
-keep class com.collegemanager.app.data.** { *; }
-keep class com.collegemanager.app.domain.** { *; }

# Entry points & services that must survive shrinking.
-keep class com.collegemanager.app.MainActivity { *; }
-keep class com.collegemanager.app.CollegeManagerApp { *; }
-keep class com.collegemanager.app.updater.** { *; }
-keep class com.collegemanager.app.settings.AppSettings { *; }

# Notification receivers, schedulers and boot receiver (manifest-declared).
-keep class com.collegemanager.app.notifications.** { *; }

# Home-screen widgets (Glance AppWidgetProviders + receivers).
-keep class com.collegemanager.app.widget.** { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class * extends android.appwidget.AppWidgetProvider { *; }

# Biometric prompt callbacks are invoked reflectively by the library.
-keep class androidx.biometric.** { *; }

# FileProvider for APK install intents.
-keep class androidx.core.content.FileProvider { *; }
-keep class * extends androidx.core.content.FileProvider { *; }

# WorkManager workers (defensive — currently unused but kept on classpath).
-keep class * extends androidx.work.ListenableWorker { *; }
-keep class * extends androidx.work.Worker { *; }
-keep class * extends androidx.work.CoroutineWorker { *; }

# Keep generic signatures/annotations so reflection-based libs keep working.
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod, Exceptions
