package com.madhumangal.plugins.external

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Binder
import android.os.Build
import dev.madhu.contract.CallerAuthSpec
import dev.madhu.contract.EcosystemPackages
import java.security.MessageDigest

/** Resolves candidate Android package names for a calling UID. */
fun interface CallingPackageResolver {
    fun resolvePackagesForUid(uid: Int): List<String>
}

/** Provides normalized SHA-256 signing certificate digests for an installed package. */
fun interface PackageCertDigestProvider {
    fun getSha256CertDigests(packageName: String): Set<String>
}

/**
 * Implements [CallerAuthSpec] verification using:
 * `Binder.getCallingUid()` -> `PackageManager.getPackagesForUid()` ->
 * `GET_SIGNING_CERTIFICATES` SHA-256 allowlist verification.
 */
class CallerCertVerifier(
    private val allowlist: Map<String, Set<String>>,
    private val packageResolver: CallingPackageResolver,
    private val certProvider: PackageCertDigestProvider,
) {
    val contractVersion: Int = CallerAuthSpec.CONTRACT_VERSION
    val requiresSignatureProtectionLevel: Boolean = CallerAuthSpec.REQUIRES_SIGNATURE_PROTECTION_LEVEL
    val trustsBareIntentCallerExtras: Boolean = CallerAuthSpec.TRUST_BARE_INTENT_CALLER_EXTRAS

    fun verifyCallingUid(callingUid: Int = Binder.getCallingUid()): CallerAuthSpec.CallerVerificationResult {
        val candidatePackages = runCatching { packageResolver.resolvePackagesForUid(callingUid) }
            .getOrDefault(emptyList())
            .filter { it.isNotBlank() }

        if (candidatePackages.isEmpty()) {
            return CallerAuthSpec.CallerVerificationResult(
                authorized = false,
                reason = "No packages resolved for Binder.getCallingUid()",
            )
        }

        val digestsByPackage = LinkedHashMap<String, Set<String>>()
        for (pkg in candidatePackages) {
            val digests = runCatching { certProvider.getSha256CertDigests(pkg) }
                .getOrDefault(emptySet())
            if (digests.isNotEmpty()) {
                digestsByPackage[pkg] = digests
            }
        }
        return verifyCallerCertificates(candidatePackages, digestsByPackage)
    }

    fun verifyPackage(packageName: String): CallerAuthSpec.CallerVerificationResult {
        val cleanPkg = packageName.trim()
        if (cleanPkg.isEmpty()) {
            return CallerAuthSpec.CallerVerificationResult(
                authorized = false,
                reason = "Package name is blank",
            )
        }
        val digests = runCatching { certProvider.getSha256CertDigests(cleanPkg) }
            .getOrDefault(emptySet())
        return verifyCallerCertificates(
            candidatePackages = listOf(cleanPkg),
            certDigestsByPackage = mapOf(cleanPkg to digests),
        )
    }

    fun verifyCallerCertificates(
        candidatePackages: List<String>,
        certDigestsByPackage: Map<String, Set<String>>,
    ): CallerAuthSpec.CallerVerificationResult {
        if (allowlist.isEmpty()) {
            return CallerAuthSpec.CallerVerificationResult(
                authorized = false,
                reason = "Allowlist is empty",
            )
        }
        return runCatching {
            CallerAuthSpec.verifyCallerCertificates(
                candidatePackages = candidatePackages,
                certDigestsByPackage = certDigestsByPackage,
                allowlist = allowlist,
            )
        }.getOrElse { err ->
            CallerAuthSpec.CallerVerificationResult(
                authorized = false,
                reason = err.message ?: "Certificate verification error",
            )
        }
    }

    companion object {
        private const val HEX_DIGITS = "0123456789ABCDEF"
        private val CANONICAL_TO_LEGACY: Map<String, String> =
            EcosystemPackages.LEGACY_TO_CANONICAL.entries.associate { (legacy, canonical) -> canonical to legacy }

        fun aliasPackagesFor(packageName: String): Set<String> {
            val clean = packageName.trim()
            if (clean.isEmpty()) return emptySet()
            val canonical = EcosystemPackages.canonicalize(clean)
            val legacy = CANONICAL_TO_LEGACY[canonical]
            return buildSet {
                add(clean)
                add(canonical)
                if (legacy != null) add(legacy)
            }
        }

        fun buildAllowlist(
            entries: Collection<CallerAuthSpec.TrustedCallerEntry>,
            expandEcosystemAliases: Boolean = true,
        ): Map<String, Set<String>> {
            val result = LinkedHashMap<String, Set<String>>()
            for (entry in entries) {
                val pkg = entry.packageName.trim()
                if (pkg.isEmpty()) continue
                val normalized = entry.sha256CertFingerprints
                    .mapNotNull { fp -> runCatching { CallerAuthSpec.normalizeSha256(fp) }.getOrNull() }
                    .toSet()
                if (normalized.isNotEmpty()) {
                    val targetPackages = if (expandEcosystemAliases) aliasPackagesFor(pkg) else setOf(pkg)
                    for (targetPkg in targetPackages) {
                        result[targetPkg] = result[targetPkg].orEmpty() + normalized
                    }
                }
            }
            return result
        }

        fun fromContext(
            context: Context,
            trustedCallers: Collection<CallerAuthSpec.TrustedCallerEntry>,
        ): CallerCertVerifier {
            val pm = (context.applicationContext ?: context).packageManager
            return CallerCertVerifier(
                allowlist = buildAllowlist(trustedCallers),
                packageResolver = CallingPackageResolver { uid ->
                    runCatching { pm.getPackagesForUid(uid)?.toList().orEmpty() }
                        .getOrDefault(emptyList())
                },
                certProvider = PackageCertDigestProvider { packageName ->
                    extractSha256DigestsFromPackageManager(pm, packageName)
                },
            )
        }

        internal fun extractSha256DigestsFromPackageManager(
            packageManager: PackageManager,
            packageName: String,
        ): Set<String> = runCatching {
            val signers: Array<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getPackageInfo(
                        packageName,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                }
                val signingInfo = info.signingInfo ?: return@runCatching emptySet()
                val rawSigners = if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
                rawSigners ?: emptyArray()
            } else {
                @Suppress("DEPRECATION")
                val info = packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                info.signatures ?: emptyArray()
            }
            signers.mapNotNull { sig -> runCatching { sha256Hex(sig) }.getOrNull() }.toSet()
        }.getOrDefault(emptySet())

        internal fun sha256Hex(signature: Signature): String {
            val digestBytes = MessageDigest.getInstance(CallerAuthSpec.DIGEST_ALGORITHM)
                .digest(signature.toByteArray())
            val sb = StringBuilder(digestBytes.size * 2)
            for (b in digestBytes) {
                val value = b.toInt() and 0xFF
                sb.append(HEX_DIGITS[value ushr 4])
                sb.append(HEX_DIGITS[value and 0x0F])
            }
            return sb.toString()
        }
    }
}
