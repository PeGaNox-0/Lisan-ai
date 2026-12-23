# Lisan AI ProGuard / R8 rules

# Preserve line numbers for local crash diagnostics without exposing raw source paths.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ONNX Runtime Android JNI bindings
-keep class ai.onnxruntime.** { *; }
-keep interface ai.onnxruntime.** { *; }

# Apache PDFBox-Android font/CMap loading
-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.**

# Room generated implementations & entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }

# ML Kit bundled Latin OCR
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# Google AI Edge LiteRT-LM JNI bindings
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**
