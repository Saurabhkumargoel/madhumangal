# ProGuard & R8 rules for Madhumangal
-keep class com.madhumangal.data.** { *; }
-keep class com.madhumangal.core.database.** { *; }
-keep class com.madhumangal.core.pluginapi.** { *; }
-keep class com.madhumangal.core.kernel.** { *; }
-keep class com.madhumangal.core.security.** { *; }
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-dontwarn org.vosk.**
