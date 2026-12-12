pluginManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/") }
        maven { url = uri("https://repo1.maven.org/maven2/") }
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
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/") }
        maven { url = uri("https://repo1.maven.org/maven2/") }
    }
}

rootProject.name = "Madhumangal"

val madhuContractDir = file("libs/madhu-contract")
if (madhuContractDir.exists() && file("libs/madhu-contract/settings.gradle.kts").exists()) {
    includeBuild("libs/madhu-contract")
}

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
