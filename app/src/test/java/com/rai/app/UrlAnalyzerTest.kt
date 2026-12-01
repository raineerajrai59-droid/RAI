package com.rai.app

import com.rai.app.domain.engine.UrlAnalyzer
import com.rai.app.domain.model.IndicatorSeverity
import com.rai.app.domain.model.SignalLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlAnalyzerTest {

    private val urlAnalyzer = UrlAnalyzer()

    @Test
    fun emptyOrWhitespaceUrl_returnsFailure() {
        assertTrue(urlAnalyzer.analyze("").isFailure)
        assertTrue(urlAnalyzer.analyze("https://example.com/with space").isFailure)
    }

    @Test
    fun cleanHttpsUrl_explainsHttpsDoesNotGuaranteeSafety() {
        val result = urlAnalyzer.analyze("https://developer.android.com/jetpack/compose").getOrThrow()
        assertTrue(result.isHttps)
        assertEquals("developer.android.com", result.host)
        assertEquals("android.com", result.registeredDomainGuess)
        assertEquals(SignalLevel.LOW, result.overallSignalLevel)
        assertTrue(result.indicators.any { it.description.contains("does not guarantee", ignoreCase = true) || it.description.contains("frequently use valid HTTPS", ignoreCase = true) })
        assertTrue(result.limitations.any { it.contains("NOT fetch", ignoreCase = true) })
    }

    @Test
    fun rawIpHttpUrl_flagsUnencryptedHttpAndIpHost() {
        val result = urlAnalyzer.analyze("http://192.168.1.40/verify-account").getOrThrow()
        assertFalse(result.isHttps)
        assertTrue(result.isIpAddressHost)
        assertTrue(result.overallSignalLevel.sortOrder >= SignalLevel.HIGH.sortOrder)
        assertTrue(result.indicators.any { it.severity == IndicatorSeverity.CAUTION && it.title.contains("IP Address") })
    }

    @Test
    fun punycodeAndSubdomainTricks_flaggedLocally() {
        val result = urlAnalyzer.analyze("https://secure.login.account.xn--pple-43d.example.com/verify").getOrThrow()
        assertTrue(result.hasPunycode)
        assertTrue(result.subdomainCount >= 3)
        assertTrue(result.overallSignalLevel.sortOrder >= SignalLevel.ELEVATED.sortOrder)
    }

    @Test
    fun userInfoAtTrickAndLookalikeDomain_flaggedHigh() {
        val result = urlAnalyzer.analyze("https://bank.com@paypa1-security-check.example.com/login").getOrThrow()
        assertTrue(result.overallSignalLevel == SignalLevel.HIGH)
        assertTrue(result.indicators.any { it.title.contains("'@' ") || it.title.contains("'@'") })
        assertTrue(result.indicators.any { it.title.contains("Lookalike") })
    }

    @Test
    fun urlShortener_flaggedAsObscuringDestination() {
        val result = urlAnalyzer.analyze("https://bit.ly/3xTestLink").getOrThrow()
        assertTrue(result.isShortenedUrl)
        assertTrue(result.overallSignalLevel.sortOrder >= SignalLevel.MODERATE.sortOrder)
    }

    @Test
    fun javascriptScheme_flaggedHighWithoutParsingAsHttp() {
        val result = urlAnalyzer.analyze("javascript:alert(1)").getOrThrow()
        assertFalse(result.isHttps)
        assertEquals(SignalLevel.HIGH, result.overallSignalLevel)
    }
}
