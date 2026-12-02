# MapLibre loads native code and reflects over style/layer classes, so keep its package intact. Without this a
# minified release build fails at map creation rather than at compile time.
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**
