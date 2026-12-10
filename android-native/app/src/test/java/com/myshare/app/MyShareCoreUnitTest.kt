package com.myshare.app

import com.myshare.app.network.BrowserWebUi
import com.myshare.app.network.NetworkUtils
import com.myshare.app.network.QrPairingCodec
import com.myshare.app.security.FileSecurityValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MyShareCoreUnitTest {
    @Test
    fun sanitizeFileName_blocksTraversalReservedNamesAndControlChars() {
        assertEquals("passwd", FileSecurityValidator.sanitizeFileName("../../etc/passwd"))
        assertEquals("evil.txt", FileSecurityValidator.sanitizeFileName("..\\..\\evil.txt"))
        assertEquals("file_CON.txt", FileSecurityValidator.sanitizeFileName("CON.txt"))
        assertEquals("photo_1__test_.jpg", FileSecurityValidator.sanitizeFileName("photo<1>:test?.jpg"))
    }

    @Test
    fun ipv4AndPortValidation_acceptsLanValuesAndRejectsMalformed() {
        assertTrue(FileSecurityValidator.isValidIpv4("192.168.1.8"))
        assertTrue(FileSecurityValidator.isValidIpv4("10.0.0.42"))
        assertFalse(FileSecurityValidator.isValidIpv4("256.1.1.1"))
        assertFalse(FileSecurityValidator.isValidIpv4("192.168.1"))

        assertTrue(FileSecurityValidator.isValidPort(53317))
        assertFalse(FileSecurityValidator.isValidPort(0))
        assertFalse(FileSecurityValidator.isValidPort(70000))
    }

    @Test
    fun extensionAndMimeValidation_enforcesSafeTypes() {
        assertFalse(FileSecurityValidator.validateExtensionAndMime("drop.exe", "application/octet-stream").isValid)
        assertFalse(FileSecurityValidator.validateExtensionAndMime("run.sh", "text/plain").isValid)
        assertFalse(FileSecurityValidator.validateExtensionAndMime("fake.apk", "image/png").isValid)
        assertTrue(
            FileSecurityValidator.validateExtensionAndMime(
                "MyShare.apk",
                "application/vnd.android.package-archive"
            ).isValid
        )
        assertTrue(FileSecurityValidator.validateExtensionAndMime("holiday.jpg", "image/jpeg").isValid)
    }

    @Test
    fun networkFormatting_matchesHumanReadableUnits() {
        assertEquals("512 B", NetworkUtils.formatBytes(512L))
        assertEquals("1.0 KB", NetworkUtils.formatBytes(1024L))
        assertEquals("0 KB/s", NetworkUtils.formatSpeed(0L))
        assertEquals("45s left", NetworkUtils.formatEta(45L))
        assertEquals("1m 5s left", NetworkUtils.formatEta(65L))
    }

    @Test
    fun qrCodecAndBrowserWebUi_supportCrossPlatformUrlsAndHtmlEscaping() {
        assertEquals("http://192.168.1.4:53317", QrPairingCodec.encodeBrowserUrl("192.168.1.4", 53317))
        assertTrue(QrPairingCodec.isSupportedQrPayload("http://192.168.1.4:53317"))
        assertTrue(QrPairingCodec.isSupportedQrPayload("myshare://pair?ip=192.168.1.4&port=53317"))
        assertFalse(QrPairingCodec.isSupportedQrPayload("javascript:alert(1)"))

        val html = BrowserWebUi.renderHtml("Phone<script>x</script>", "#42-A")
        assertFalse(html.contains("<script>x</script>"))
        assertTrue(html.contains("&lt;script&gt;x&lt;/script&gt;"))
        assertTrue(html.contains("/api/offer"))
        assertTrue(html.contains("/api/upload"))
        assertTrue(html.contains("/api/download"))
    }
}
