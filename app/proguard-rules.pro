# Strip debug/verbose logs in release builds to protect user privacy
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Keep IME service, settings activities, and Direct Boot providers
-keep class com.fastkeyboard.ime.KeyboardService { *; }
-keep class com.fastkeyboard.ui.SettingsActivity { *; }
-keep class com.fastkeyboard.ui.PermissionProxyActivity { *; }
-keep class com.fastkeyboard.app.FastKeyboardApplication { *; }

# Keep WorkManager worker instantiated via reflection
-keepclassmembers class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep Room database / entities & suppress optional annotation warnings
-keep class * extends androidx.room.RoomDatabase
-dontwarn org.jetbrains.annotations.**
-dontwarn javax.annotation.**

# Preserve optional on-device AI / translation SDK classes safely
-keep class com.google.ai.edge.litert.** { *; }
-dontwarn com.google.ai.edge.litert.**
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
