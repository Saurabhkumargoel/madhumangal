import org.gradle.api.tasks.testing.Test
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.jvm.toolchain.JavaToolchainService

// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.ksp) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.hilt.android) apply false
}

subprojects {
    tasks.withType(Test::class.java).configureEach {
        val toolchainService = project.extensions.findByType(JavaToolchainService::class.java)
        if (toolchainService != null) {
            javaLauncher.set(
                toolchainService.launcherFor {
                    languageVersion.set(JavaLanguageVersion.of(17))
                }
            )
        }
    }

    pluginManager.withPlugin("com.android.library") {
        tasks.register("testCoreDebugUnitTest") {
            group = "verification"
            description = "Runs debug unit tests for Android library modules when verifying the core flavor."
            dependsOn("testDebugUnitTest")
        }
    }
}
