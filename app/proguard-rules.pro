# ProGuard & R8 rules for Madhumangal
-keep class com.madhumangal.** { *; }
-keep class com.madhumangal.data.** { *; }
-keep class com.madhumangal.core.database.** { *; }
-keep class com.madhumangal.core.pluginapi.** { *; }
-keep class com.madhumangal.core.kernel.** { *; }
-keep class com.madhumangal.core.security.** { *; }
-keep class com.madhumangal.plugins.** { *; }

# Keep Hilt EntryPoints, Modules, ViewModels, and @IntoSet MadhuPlugin implementations
-keep class * implements com.madhumangal.core.pluginapi.MadhuPlugin { *; }
-keep @dagger.Module class * { *; }
-keep @dagger.hilt.InstallIn class * { *; }
-keep @dagger.hilt.EntryPoint interface * { *; }
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-dontwarn dagger.hilt.**

# Keep Vosk JNI & JNA bindings intact under R8
-keep class org.vosk.** { *; }
-keepclassmembers class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.Library { *; }
-keep class * extends com.sun.jna.Structure { *; }
-dontwarn org.vosk.**
-dontwarn com.sun.jna.**

# Keep Tink AEAD & Android Keystore primitives
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**

# Keep Shizuku reflection targets intact under R8
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-dontwarn rikka.shizuku.**
-dontwarn moe.shizuku.**

# Keep Room Databases, Entities, DAOs & Migrations
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class * extends androidx.room.migration.Migration { *; }

# Keep Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses, Signature
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class com.madhumangal.**$$serializer { *; }
-keepclassmembers class **$$serializer { *; }
-keepclassmembers class com.madhumangal.** {
    *** Companion;
}
-keepclasseswithmembers class com.madhumangal.** {
    kotlinx.serialization.KSerializer serializer(...);
}
