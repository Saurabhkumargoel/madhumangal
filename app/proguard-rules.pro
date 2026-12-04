# ProGuard & R8 rules for Madhumangal
-keep class com.madhumangal.data.** { *; }
-keep class com.madhumangal.core.database.** { *; }
-keep class com.madhumangal.core.pluginapi.** { *; }
-keep class com.madhumangal.core.kernel.** { *; }
-keep class com.madhumangal.core.security.** { *; }
-keep class com.madhumangal.plugins.** { *; }

# Keep Hilt EntryPoints, Modules, and @IntoSet MadhuPlugin implementations
-keep class * implements com.madhumangal.core.pluginapi.MadhuPlugin { *; }
-keep @dagger.Module class * { *; }
-keep @dagger.hilt.InstallIn class * { *; }
-keep @dagger.hilt.EntryPoint interface * { *; }

# Keep Vosk JNI & JNA bindings intact under R8
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class com.sun.jna.** { *; }
-dontwarn org.vosk.**
-dontwarn com.sun.jna.**

# Keep Tink AEAD & Android Keystore primitives
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**

# Keep Kotlinx Serialization & Room Migrations
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class **$$serializer { *; }
-keep class * extends androidx.room.migration.Migration { *; }
