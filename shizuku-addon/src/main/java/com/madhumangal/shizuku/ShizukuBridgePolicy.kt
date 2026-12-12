package com.madhumangal.shizuku

import java.util.Locale

enum class ForegroundSilenceReason {
    ACTIVE_CALL,
    BANKING_APP
}

/**
 * Pure-Kotlin allowlist validator and command builder for :shizuku-addon.
 * ZERO arbitrary shell execution is permitted; every command is built from
 * strict static templates and validated package identifiers.
 */
object ShizukuBridgePolicy {

    const val CORE_PACKAGE = "io.github.fossrevive.madhumangal"
    const val ADDON_PACKAGE = "io.github.fossrevive.madhumangal.shizuku"
    const val ACTION_SHIZUKU_SILENCE_SIGNAL = "com.madhumangal.action.SHIZUKU_SILENCE_SIGNAL"
    const val EXTRA_SILENCE_ACTIVE = "silence_active"
    const val EXTRA_SILENCE_REASON = "silence_reason"
    const val EXTRA_TARGET_MODE = "target_mode"
    const val EXTRA_FOREGROUND_PACKAGE = "foreground_package"

    private val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
    private val SHELL_META_REGEX = Regex("[;|&`$()<>\\\\\"'\\s\\r\\n]")

    private val PROTECTED_PACKAGES: Set<String> = setOf(
        CORE_PACKAGE,
        ADDON_PACKAGE,
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.telecom",
        "com.android.server.telecom",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.launcher",
        "com.android.launcher3",
        "com.google.android.apps.nexuslauncher",
        "com.sec.android.app.launcher",
        "com.miui.home",
        "com.oppo.launcher",
        "com.oneplus.launcher",
        "com.android.vending",
        "com.google.android.gms",
        "com.google.android.gsf",
        "moe.shizuku.privileged.api",
        "rikka.shizuku"
    )

    private val PROTECTED_PREFIXES: List<String> = listOf(
        "com.android.providers.",
        "com.android.internal.",
        "com.google.android.providers.",
        "android.ext."
    )

    private val PROTECTED_KEYWORDS: Set<String> = setOf(
        "systemui",
        "launcher",
        "settings",
        "telecom",
        "dialer",
        "incallui",
        "inputmethod",
        "keyboard",
        "shizuku",
        "packageinstaller",
        "permissioncontroller"
    )

    private val CALL_EXACT_PACKAGES: Set<String> = setOf(
        "com.android.telecom",
        "com.android.server.telecom",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.google.android.apps.meetings",
        "us.zoom.videomeetings",
        "com.microsoft.teams"
    )

    private val CALL_KEYWORDS: Set<String> = setOf(
        "telecom",
        "dialer",
        "incallui",
        "whatsapp",
        "meetings",
        "zoom"
    )

    private val BANKING_EXACT_PACKAGES: Set<String> = setOf(
        "com.google.android.apps.nbu.paisa.user",
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp",
        "com.sbi.lotusintouch",
        "com.sbi.sbifreedomplus",
        "com.csam.icici.bank.imobile",
        "com.snapwork.hdfc",
        "com.hdfc.retail.netbanking",
        "com.axis.mobile",
        "com.kotak.mobile.banking",
        "com.dreamplug.androidapp"
    )

    private val BANKING_KEYWORDS: Set<String> = setOf(
        "bank",
        "banking",
        "upi",
        "paytm",
        "phonepe",
        "gpay",
        "bhim",
        "hdfc",
        "icici",
        "sbi",
        "kotak",
        "paisa"
    )

    val DEFAULT_DEEP_WORK_ALLOWLIST: List<String> = listOf(
        "com.instagram.android",
        "com.zhiliaoapp.musically",
        "com.google.android.youtube",
        "com.twitter.android",
        "com.reddit.frontpage",
        "com.facebook.katana"
    )

    fun validatePackageName(rawPackage: String): Result<String> {
        val pkg = rawPackage.trim()
        if (pkg.isEmpty() || pkg.length > 128) {
            return Result.failure(IllegalArgumentException("Package name is empty or too long"))
        }
        if (SHELL_META_REGEX.containsMatchIn(pkg)) {
            return Result.failure(SecurityException("Rejected shell metacharacters in package name"))
        }
        if (!PACKAGE_REGEX.matches(pkg)) {
            return Result.failure(IllegalArgumentException("Invalid Android package identifier: $pkg"))
        }
        return Result.success(pkg)
    }

    fun isSuspendAllowed(rawPackage: String): Boolean {
        val pkg = validatePackageName(rawPackage).getOrNull()?.lowercase(Locale.ROOT) ?: return false
        if (pkg in PROTECTED_PACKAGES) return false
        if (PROTECTED_PREFIXES.any { pkg.startsWith(it) }) return false
        val segments = pkg.split('.')
        if (segments.any { seg -> PROTECTED_KEYWORDS.any { kw -> seg.contains(kw) } }) {
            return false
        }
        return true
    }

    fun buildDozeWhitelistCommand(enable: Boolean): List<String> {
        val arg = if (enable) "+$CORE_PACKAGE" else "-$CORE_PACKAGE"
        return listOf("dumpsys", "deviceidle", "whitelist", arg)
    }

    fun buildBackgroundAppOpsCommand(enable: Boolean): List<String> {
        val mode = if (enable) "allow" else "default"
        return listOf("appops", "set", CORE_PACKAGE, "RUN_ANY_IN_BACKGROUND", mode)
    }

    fun buildForegroundQueryCommand(): List<String> =
        listOf("dumpsys", "activity", "activities")

    fun buildSuspendCommand(packageName: String): Result<List<String>> {
        val pkg = validatePackageName(packageName).getOrElse { return Result.failure(it) }
        if (!isSuspendAllowed(pkg)) {
            return Result.failure(SecurityException("Refusing to suspend protected package: $pkg"))
        }
        return Result.success(listOf("pm", "suspend", "--user", "0", pkg))
    }

    fun buildUnsuspendCommand(packageName: String): Result<List<String>> {
        val pkg = validatePackageName(packageName).getOrElse { return Result.failure(it) }
        if (!isSuspendAllowed(pkg)) {
            return Result.failure(SecurityException("Refusing pm unsuspend on protected package: $pkg"))
        }
        return Result.success(listOf("pm", "unsuspend", "--user", "0", pkg))
    }

    fun validateAllowlistedCommand(argv: List<String>): Result<List<String>> {
        if (argv.isEmpty()) {
            return Result.failure(IllegalArgumentException("Empty command"))
        }
        if (argv.any { it.isBlank() || SHELL_META_REGEX.containsMatchIn(it) }) {
            return Result.failure(SecurityException("Shell metacharacters or whitespace rejected"))
        }
        val allowed = when {
            argv == buildDozeWhitelistCommand(true) -> true
            argv == buildDozeWhitelistCommand(false) -> true
            argv == buildBackgroundAppOpsCommand(true) -> true
            argv == buildBackgroundAppOpsCommand(false) -> true
            argv == buildForegroundQueryCommand() -> true
            argv.size == 5 && argv[0] == "pm" && (argv[1] == "suspend" || argv[1] == "unsuspend") &&
                argv[2] == "--user" && argv[3] == "0" && isSuspendAllowed(argv[4]) -> true
            else -> false
        }
        return if (allowed) {
            Result.success(argv)
        } else {
            Result.failure(SecurityException("Command is not in ShizukuBridgePolicy allowlist: ${argv.firstOrNull()}"))
        }
    }

    fun classifyForegroundApp(rawPackage: String): ForegroundSilenceReason? {
        val pkg = validatePackageName(rawPackage).getOrNull()?.lowercase(Locale.ROOT) ?: return null
        if (pkg in CALL_EXACT_PACKAGES) return ForegroundSilenceReason.ACTIVE_CALL
        val segments = pkg.split('.')
        if (segments.any { it in CALL_KEYWORDS } || pkg.contains("dialer") || pkg.contains("telecom")) {
            return ForegroundSilenceReason.ACTIVE_CALL
        }
        if (pkg in BANKING_EXACT_PACKAGES) return ForegroundSilenceReason.BANKING_APP
        if (segments.any { seg -> BANKING_KEYWORDS.any { kw -> seg == kw || seg.contains(kw) } }) {
            return ForegroundSilenceReason.BANKING_APP
        }
        return null
    }

    fun parseForegroundPackageFromDumpsys(dumpsysOutput: String): String? {
        val patterns = listOf(
            Regex("""topResumedActivity=ActivityRecord\{[^\s]+\s+\S+\s+([a-zA-Z0-9_.]+)/"""),
            Regex("""mResumedActivity:\s+ActivityRecord\{[^\s]+\s+\S+\s+([a-zA-Z0-9_.]+)/"""),
            Regex("""mCurrentFocus=Window\{[^\s]+\s+\S+\s+([a-zA-Z0-9_.]+)/""")
        )
        for (pattern in patterns) {
            val match = pattern.find(dumpsysOutput) ?: continue
            val candidate = match.groupValues.getOrNull(1).orEmpty()
            val validated = validatePackageName(candidate).getOrNull()
            if (validated != null) return validated
        }
        return null
    }
}
