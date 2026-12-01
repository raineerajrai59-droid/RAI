package com.rai.app.domain.engine

import com.rai.app.domain.model.IndicatorSeverity
import com.rai.app.domain.model.SignalLevel
import com.rai.app.domain.model.UrlAnalysisResult
import com.rai.app.domain.model.UrlIndicator
import com.rai.app.domain.share.ShareContentParser
import java.net.URI

/**
 * Local-only, SSRF-safe URL structure and heuristic inspector.
 * Never fetches user-supplied URLs or makes network calls.
 */
class UrlAnalyzer {

    fun analyze(rawInput: String): Result<UrlAnalysisResult> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter a URL to inspect."))
        }
        if (trimmed.length > MAX_URL_LENGTH) {
            return Result.failure(IllegalArgumentException("URL exceeds maximum supported length ($MAX_URL_LENGTH characters)."))
        }
        if (trimmed.any { it.isWhitespace() }) {
            return Result.failure(IllegalArgumentException("URLs cannot contain spaces. Paste a single link."))
        }

        val lower = trimmed.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("data:") || lower.startsWith("file:")) {
            return Result.success(
                UrlAnalysisResult(
                    originalUrl = trimmed,
                    normalizedUrl = trimmed,
                    scheme = lower.substringBefore(":"),
                    isHttps = false,
                    host = "(non-web scheme)",
                    registeredDomainGuess = "(none)",
                    subdomainCount = 0,
                    port = null,
                    pathAndQuery = "",
                    hasPunycode = false,
                    isIpAddressHost = false,
                    isShortenedUrl = false,
                    indicators = listOf(
                        UrlIndicator(
                            title = "Non-Standard Executable or Local Scheme",
                            description = "This link uses '${lower.substringBefore(":")}:' instead of http/https, which can execute scripts or reference local resources.",
                            severity = IndicatorSeverity.CAUTION,
                            matchedSegment = lower.substringBefore(":")
                        )
                    ),
                    overallSignalLevel = SignalLevel.HIGH,
                    explanation = "Non-HTTP link schemes like javascript: or data: are unusual in normal messages and require high caution.",
                    recommendations = listOf(
                        "Do not open or paste executable URI schemes into a browser.",
                        "Verify the source through an official app or typed website."
                    ),
                    limitations = DEFAULT_URL_LIMITATIONS
                )
            )
        }

        val normalized = if (lower.startsWith("http://") || lower.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }

        val parsedUri = runCatching { URI(normalized) }.getOrNull()
        val host = extractHost(parsedUri, normalized)
            ?: return Result.failure(IllegalArgumentException("Unable to parse a valid domain or host from this link."))

        val scheme = (parsedUri?.scheme ?: "https").lowercase()
        val isHttps = scheme == "https"
        val port = parsedUri?.port?.takeIf { it > 0 }
        val rawPath = buildString {
            append(parsedUri?.rawPath.orEmpty())
            if (!parsedUri?.rawQuery.isNullOrBlank()) {
                append("?").append(parsedUri?.rawQuery)
            }
        }

        val lowerHost = host.lowercase()
        val labels = lowerHost.split(".").filter { it.isNotEmpty() }
        val registeredDomainGuess = if (labels.size >= 2) {
            "${labels[labels.size - 2]}.${labels.last()}"
        } else {
            lowerHost
        }

        val isIpHost = isIpAddress(lowerHost)
        val subdomainCount = if (isIpHost) 0 else (labels.size - 2).coerceAtLeast(0)
        val hasPunycode = labels.any { it.startsWith("xn--") }
        val hasNonAsciiHost = host.any { it.code > 127 }
        val isShortener = SHORTENER_DOMAINS.contains(lowerHost) || SHORTENER_DOMAINS.contains(registeredDomainGuess)
        val hasUserInfo = !parsedUri?.rawUserInfo.isNullOrEmpty() || normalized.substringAfter("://").substringBefore("/").contains("@")

        val indicators = mutableListOf<UrlIndicator>()
        var score = 0

        // 1. Scheme inspection (explicitly clarify HTTPS != Safe)
        if (!isHttps) {
            score += 18
            indicators += UrlIndicator(
                title = "Unencrypted HTTP Link",
                description = "Traffic over HTTP is not encrypted in transit. Avoid entering passwords or personal data.",
                severity = IndicatorSeverity.CAUTION,
                matchedSegment = "http://"
            )
        } else {
            indicators += UrlIndicator(
                title = "Uses HTTPS (Encryption Only — Not Proof of Safety)",
                description = "HTTPS encrypts data in transit, but deceptive or phishing websites frequently use valid HTTPS certificates too.",
                severity = IndicatorSeverity.INFO,
                matchedSegment = "https://"
            )
        }

        // 2. Userinfo '@' deception
        if (hasUserInfo) {
            score += 26
            indicators += UrlIndicator(
                title = "Embedded '@' Credentials / Authority Trick",
                description = "Text before '@' in a URL can disguise the true destination host shown after '@'.",
                severity = IndicatorSeverity.CAUTION,
                matchedSegment = "@"
            )
        }

        // 3. IP-address host
        if (isIpHost) {
            score += 24
            indicators += UrlIndicator(
                title = "Direct IP Address Instead of Domain Name",
                description = "Public services rarely ask users to log in via raw IP addresses. Private IPs may also target internal networks.",
                severity = IndicatorSeverity.CAUTION,
                matchedSegment = host
            )
        }

        // 4. Punycode / Unicode homograph awareness
        if (hasPunycode || hasNonAsciiHost) {
            score += 20
            indicators += UrlIndicator(
                title = "Punycode / Internationalized Domain Characters",
                description = "Domains with 'xn--' or non-ASCII characters can occasionally mimic familiar Latin letters (homograph lookalikes).",
                severity = IndicatorSeverity.CAUTION,
                matchedSegment = host
            )
        }

        // 5. URL shortener
        if (isShortener) {
            score += 14
            indicators += UrlIndicator(
                title = "URL Shortener Obscures Final Destination",
                description = "Shortened links hide the true target domain until opened. RAI does not follow redirects automatically for your safety.",
                severity = IndicatorSeverity.NOTICE,
                matchedSegment = registeredDomainGuess
            )
        }

        // 6. Excessive subdomains
        if (subdomainCount >= 3) {
            score += 14
            indicators += UrlIndicator(
                title = "Excessive Subdomains ($subdomainCount levels)",
                description = "Deeply nested subdomains can push a familiar brand name to the left while the real domain sits on the far right.",
                severity = IndicatorSeverity.NOTICE,
                matchedSegment = host
            )
        }

        // 7. Unusual port
        if (port != null && port !in setOf(80, 443)) {
            score += 12
            indicators += UrlIndicator(
                title = "Non-Standard Network Port (:$port)",
                description = "Standard web links rarely include explicit non-standard port numbers.",
                severity = IndicatorSeverity.NOTICE,
                matchedSegment = ":$port"
            )
        }

        // 8. Suspicious keywords in domain/path
        val matchedKeywords = SUSPICIOUS_KEYWORDS.filter { kw ->
            lowerHost.contains(kw) || rawPath.lowercase().contains(kw)
        }
        if (matchedKeywords.isNotEmpty()) {
            score += (matchedKeywords.size * 6).coerceAtMost(18)
            indicators += UrlIndicator(
                title = "Action / Account Keywords in URL",
                description = "Contains sensitive action terms (${matchedKeywords.take(4).joinToString(", ")}) often seen in credential or payment prompts.",
                severity = if (matchedKeywords.size >= 2) IndicatorSeverity.CAUTION else IndicatorSeverity.NOTICE,
                matchedSegment = matchedKeywords.first()
            )
        }

        // 9. Brand-impersonation / lookalike heuristic
        val brandHit = detectLookalikePattern(lowerHost, registeredDomainGuess)
        if (brandHit != null) {
            score += 22
            indicators += UrlIndicator(
                title = "Potential Lookalike or Hyphenated Brand Pattern",
                description = brandHit,
                severity = IndicatorSeverity.CAUTION,
                matchedSegment = host
            )
        }

        // 10. Suspiciously long / noisy domain hyphens
        val hyphenCount = lowerHost.count { it == '-' }
        if (hyphenCount >= 3) {
            score += 10
            indicators += UrlIndicator(
                title = "Multiple Hyphens in Domain ($hyphenCount)",
                description = "Domains stacked with hyphens are commonly used to mimic legitimate services.",
                severity = IndicatorSeverity.NOTICE,
                matchedSegment = host
            )
        }

        // 11. Social media / platform URL awareness (never pretend video/audio was analyzed from URL)
        val socialPlatform = ShareContentParser.detectSocialPlatform(normalized)
        val isSocialLink = socialPlatform != null
        if (isSocialLink) {
            indicators += UrlIndicator(
                title = "$socialPlatform Link — Media Not Directly Accessible",
                description = "RAI received the link, but the actual media was not accessible for direct analysis. RAI does not bypass platform access controls or scrape remote videos.",
                severity = IndicatorSeverity.INFO,
                matchedSegment = registeredDomainGuess
            )
        }

        val signalLevel = when {
            score >= 40 -> SignalLevel.HIGH
            score >= 22 -> SignalLevel.ELEVATED
            score >= 10 -> SignalLevel.MODERATE
            else -> SignalLevel.LOW
        }

        val explanation = buildString {
            if (isSocialLink) {
                append("RAI received the link, but the actual media was not accessible for direct analysis. ")
            }
            append("Parsed host '$host' (base domain '$registeredDomainGuess'). ")
            val cautionCount = indicators.count { it.severity == IndicatorSeverity.CAUTION }
            val noticeCount = indicators.count { it.severity == IndicatorSeverity.NOTICE }
            if (cautionCount == 0 && noticeCount == 0) {
                append("No structural obfuscation cues were detected locally. Remember that HTTPS and clean domain structure still do not guarantee trustworthiness.")
            } else {
                append("Detected $cautionCount caution indicator(s) and $noticeCount notable structural pattern(s) locally without opening the page.")
            }
        }

        val recommendations = buildList {
            if (isSocialLink) {
                add("Share the actual video or audio file to RAI if $socialPlatform or your device allows exporting it.")
                add("Copy and paste the post caption or video transcript into RAI for text influence analysis.")
                add("Take a screenshot of the post or video captions and analyze it via Image OCR.")
            }
            add("Check the rightmost registered domain ('$registeredDomainGuess') rather than subdomains on the left.")
            if (!isHttps) add("Do not submit passwords, OTPs, or payment details over unencrypted HTTP.")
            if (isShortener) add("Ask the sender for the full unshortened URL or navigate directly to the official site.")
            if (signalLevel == SignalLevel.ELEVATED || signalLevel == SignalLevel.HIGH) {
                add("Avoid opening this link directly; instead open your browser and type the official website address yourself.")
            }
            add("HTTPS indicates encrypted transport only—it never certifies the website owner's trustworthiness.")
        }

        return Result.success(
            UrlAnalysisResult(
                originalUrl = trimmed,
                normalizedUrl = normalized,
                scheme = scheme,
                isHttps = isHttps,
                host = host,
                registeredDomainGuess = registeredDomainGuess,
                subdomainCount = subdomainCount,
                port = port,
                pathAndQuery = rawPath,
                hasPunycode = hasPunycode,
                isIpAddressHost = isIpHost,
                isShortenedUrl = isShortener,
                isSocialMediaLink = isSocialLink,
                platformName = socialPlatform,
                indicators = indicators,
                overallSignalLevel = signalLevel,
                explanation = explanation,
                recommendations = recommendations,
                limitations = DEFAULT_URL_LIMITATIONS
            )
        )
    }

    private fun extractHost(uri: URI?, normalized: String): String? {
        val rawHost = uri?.host?.takeIf { it.isNotBlank() }
        if (rawHost != null) return rawHost

        // Handle IDN / bracketed or unusual authorities safely without network calls
        val afterScheme = normalized.substringAfter("://", "")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
            .substringAfterLast("@")
        val withoutPort = if (afterScheme.startsWith("[")) {
            afterScheme.substringBefore("]") + "]"
        } else {
            afterScheme.substringBefore(":")
        }
        return withoutPort.takeIf { it.isNotBlank() && (it.contains(".") || it.startsWith("[")) }
    }

    private fun isIpAddress(host: String): Boolean {
        val ipv4 = Regex("""^(\d{1,3}\.){3}\d{1,3}$""")
        val decimalIp = Regex("""^\d{8,12}$""")
        val hexIp = Regex("""^0x[0-9a-f]+$""", RegexOption.IGNORE_CASE)
        val ipv6 = host.startsWith("[") && host.contains(":")
        return ipv4.matches(host) || decimalIp.matches(host) || hexIp.matches(host) || ipv6
    }

    private fun detectLookalikePattern(lowerHost: String, registeredDomain: String): String? {
        val digitSubstituted = listOf(
            Regex("""paypa[1l]|p[a4]ypal""") to "paypal.com",
            Regex("""g[0o]{2}gle|go0gle""") to "google.com",
            Regex("""amaz[0o]n|arnazon""") to "amazon.com",
            Regex("""micr[0o]s[0o]ft|rnicrosoft""") to "microsoft.com",
            Regex("""app[1l]e""") to "apple.com"
        )
        for ((pattern, target) in digitSubstituted) {
            if (pattern.containsMatchIn(lowerHost) && registeredDomain != target) {
                return "Domain characters resemble '$target' using digit or character substitutions."
            }
        }

        val protectedBrands = listOf("paypal", "amazon", "google", "microsoft", "apple", "netflix", "sbi", "hdfc", "icici")
        for (brand in protectedBrands) {
            val officialDomains = setOf("$brand.com", "$brand.co.in", "$brand.in", "$brand.org")
            if (lowerHost.contains(brand) && registeredDomain !in officialDomains) {
                return "Brand keyword '$brand' appears inside '$lowerHost', while the registered domain is '$registeredDomain'."
            }
        }
        return null
    }

    companion object {
        const val MAX_URL_LENGTH = 2048

        private val SHORTENER_DOMAINS = setOf(
            "bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd",
            "rb.gy", "cutt.ly", "shorturl.at", "buff.ly", "tiny.cc", "lnkd.in"
        )

        private val SUSPICIOUS_KEYWORDS = listOf(
            "verify", "login", "signin", "kyc", "update-account", "secure-check",
            "suspended", "unlock", "claim-reward", "prize", "bonus", "password", "wallet"
        )

        val DEFAULT_URL_LIMITATIONS = listOf(
            "Inspected strictly offline using local URL parsing and structural heuristics.",
            "RAI does NOT fetch, resolve, or connect to submitted URLs (prevents SSRF and IP exposure).",
            "This link has NOT been checked against a live remote threat-intelligence database.",
            "HTTPS means encrypted transit only—it never proves a website is safe or authentic."
        )
    }
}
