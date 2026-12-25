# ZXing barcode scanner (QR import) — keep CaptureActivity & decoding classes
# so R8 doesn't strip them from release builds.
-keep class com.journeyapps.barcodescanner.** { *; }
-keep class com.google.zxing.** { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep <methods>;
}
-dontwarn com.google.zxing.**
