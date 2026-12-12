---
trigger: glob
globs: "*.gradle.kts, gradle/libs.versions.toml, AndroidManifest.xml, proguard-rules.pro"
---
# Android Build, SDK & Artifact Verification

1. **SDK & Toolchain Baseline:**
   - `compileSdk = 36`
   - `targetSdk = 36`
   - `minSdk = 26`
   - `JDK 17` (`JavaVersion.VERSION_17`, `jvmTarget = "17"`)
2. **Application Identity:**
   - `rootProject.name = "Madhumangal"`
   - `applicationId = "io.github.fossrevive.madhumangal"`
   - `namespace = "com.madhumangal"`
   - Zero legacy `GoodEcho` or `com.echo` references anywhere in Gradle scripts, manifests, XML resources, or ProGuard configs.
3. **Dynamic Timestamped Versioning & APK Export:**
   - Compute `versionName = "0.0.$buildTimestamp"` dynamically from build time (`yyyy.MM.dd.HHmm`).
   - Export debug APK via `exportApkToShared` to `.shared/Madhumangal_v${versionName}.apk`.
   - Never overwrite stale APKs or emit static filenames (`app-debug.apk` only or `GoodEcho_*.apk`).
4. **Release Optimization & ProGuard:**
   - Enable R8 (`isMinifyEnabled = true`) for release builds alongside accurate `com.madhumangal.**` keep rules in `proguard-rules.pro` for serialization, JNI, Room, and Hilt entry points.
5. **Cross-Platform Disk Verification:**
   - After `./gradlew assembleDebug`, verify in bash/WSL or PowerShell that the newest `.shared/Madhumangal_v*.apk` exists, has non-zero byte size, and carries the current session timestamp.
   - Do NOT enforce an arbitrary `> 50 MB` file size floor as modularization shrinks APK weight.
