# The reading library is called from its own native code.
-keep class ai.onnxruntime.** { *; }
-dontwarn javax.naming.**
-keep class zxingcpp.** { *; }
