# Keep ONNX Runtime JNI classes & native method callbacks
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# Keep ML Kit Latin + Chinese OCR dynamic components
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# Keep CameraX & Coil reflective internals
-keep class androidx.camera.** { *; }
-dontwarn androidx.camera.**
-dontwarn coil3.**
-dontwarn dev.chrisbanes.haze.**

# Keep app data models and BroadcastReceivers / Services
-keep class com.medassist.app.MedicationAlarmService { *; }
-keep class com.medassist.app.AlarmRingingActivity { *; }
-keep class com.medassist.app.AlarmActionReceiver { *; }
-keep class com.medassist.app.ReminderReceiver { *; }
-keep class com.medassist.app.BootCompletedReceiver { *; }
