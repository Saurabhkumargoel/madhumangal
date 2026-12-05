package com.madhumangal.ui.screens

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class SupportChannelKind {
    GITHUB_SPONSORS,
    LIBERAPAY,
    UPI,
    GITHUB_ISSUES,
    GITHUB_STAR
}

data class SupportChannel(
    val kind: SupportChannelKind,
    val label: String,
    val labelHi: String,
    val urlOrVpa: String
)

object SupportConfig {
    const val GITHUB_REPO_URL = "https://github.com/Saurabhkumargoel/madhumangal"
    const val GITHUB_ISSUES_URL = "https://github.com/Saurabhkumargoel/madhumangal/issues"
    const val GITHUB_SPONSORS_URL = "https://github.com/sponsors/Saurabhkumargoel"
    const val LIBERAPAY_URL = ""
    const val UPI_VPA = ""
    const val UPI_PAYEE_NAME = "Saurabh Goel"

    fun buildUpiPaymentUri(
        vpa: String,
        payeeName: String = UPI_PAYEE_NAME,
        note: String = "Madhumangal Support",
        amountInr: Int? = null
    ): String? {
        val cleanVpa = vpa.trim()
        if (cleanVpa.isEmpty()) return null

        val cleanPayee = payeeName.trim().ifEmpty { UPI_PAYEE_NAME }
        val cleanNote = note.trim().ifEmpty { "Madhumangal Support" }

        val sb = StringBuilder("upi://pay?pa=")
            .append(rfcEncode(cleanVpa))
            .append("&pn=")
            .append(rfcEncode(cleanPayee))
            .append("&tn=")
            .append(rfcEncode(cleanNote))
            .append("&cu=INR")

        if (amountInr != null && amountInr > 0) {
            sb.append("&am=").append(amountInr)
        }
        return sb.toString()
    }

    fun visibleChannels(
        sponsorsUrl: String = GITHUB_SPONSORS_URL,
        liberapayUrl: String = LIBERAPAY_URL,
        upiVpa: String = UPI_VPA,
        issuesUrl: String = GITHUB_ISSUES_URL,
        repoUrl: String = GITHUB_REPO_URL
    ): List<SupportChannel> {
        val candidates = listOf(
            SupportChannel(
                kind = SupportChannelKind.GITHUB_SPONSORS,
                label = "Sponsor on GitHub",
                labelHi = "GitHub पर स्पॉन्सर करें",
                urlOrVpa = sponsorsUrl.trim()
            ),
            SupportChannel(
                kind = SupportChannelKind.LIBERAPAY,
                label = "Donate via Liberapay",
                labelHi = "Liberapay से सहयोग करें",
                urlOrVpa = liberapayUrl.trim()
            ),
            SupportChannel(
                kind = SupportChannelKind.UPI,
                label = "Support via UPI",
                labelHi = "UPI से सहयोग करें",
                urlOrVpa = upiVpa.trim()
            ),
            SupportChannel(
                kind = SupportChannelKind.GITHUB_ISSUES,
                label = "Report Issue / Feedback",
                labelHi = "समस्या या सुझाव भेजें",
                urlOrVpa = issuesUrl.trim()
            ),
            SupportChannel(
                kind = SupportChannelKind.GITHUB_STAR,
                label = "Star on GitHub",
                labelHi = "GitHub पर स्टार दें",
                urlOrVpa = repoUrl.trim()
            )
        )
        return candidates.filter { it.urlOrVpa.isNotBlank() }
    }

    private fun rfcEncode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
}
