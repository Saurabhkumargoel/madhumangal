pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Madhumangal"
include(
    ":app",
    ":shizuku-addon",
    ":core:plugin-api",
    ":core:kernel",
    ":core:audio",
    ":core:database",
    ":core:security",
    ":plugins:stt-vosk",
    ":plugins:stt-android",
    ":plugins:diarization-sherpa",
    ":plugins:voice-interrupter",
    ":plugins:action-calendar",
    ":plugins:action-alarm",
    ":plugins:action-bot-bridge",
    ":plugins:trigger-geofence",
    ":plugins:llm-gemini",
    ":plugins:llm-lan-spooler",
    ":plugins:llm-router",
    ":plugins:mode-policies",
    ":plugins:personalization",
    ":plugins:telemetry-optin"
)
