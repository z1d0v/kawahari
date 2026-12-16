# Kawahari R8 / ProGuard rules — fast, small release builds with full safety for MapLibre, BRouter & OkHttp

# Keep BRouter core, expressions & our package-private voice-hint reader intact
-keep class btools.** { *; }
-dontwarn btools.**

# Keep MapLibre Android JNI hooks, GeoJSON & Gson models intact
-keep class org.maplibre.android.** { *; }
-keep class org.maplibre.geojson.** { *; }
-dontwarn org.maplibre.**

# Keep Gson / serialization type signatures
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations
-keep class com.google.gson.** { *; }
-dontwarn com.google.gson.**

# OkHttp / Okio optional JVM-only providers
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**

# Keep Kawahari enums & model valueOf methods
-keepclassmembers enum io.github.z1d0v.kawahari.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Strip verbose debug logging in release builds for extra speed
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
