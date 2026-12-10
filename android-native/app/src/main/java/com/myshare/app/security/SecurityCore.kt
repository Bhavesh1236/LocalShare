package com.myshare.app.security

import java.io.File
import java.io.InputStream
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import kotlin.math.abs

data class ValidationResult(val isValid: Boolean, val reason: String? = null)

object FileSecurityValidator {
    const val MAX_SINGLE_FILE_BYTES = 4L * 1024L * 1024L * 1024L // 4 GB
    const val MAX_SESSION_TOTAL_BYTES = 16L * 1024L * 1024L * 1024L // 16 GB
    const val MAX_FILES_PER_SESSION = 500
    const val MAX_ARCHIVE_ENTRIES = 10_000
    const val MAX_ARCHIVE_UNCOMPRESSED_BYTES = 2L * 1024L * 1024L * 1024L // 2 GB

    private val ipv4Regex = Regex(
        "^((25[0-5]|2[0-4]\\d|[01]?\\d\\d?)\\.){3}(25[0-5]|2[0-4]\\d|[01]?\\d\\d?)$"
    )
    private val bidiControlRegex = Regex("[\\u202A-\\u202E\\u2066-\\u2069\\u0000-\\u001F]")
    private val illegalFilenameRegex = Regex("[<>:\"/\\\\|?*]")
    private val reservedNames = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    )
    private val blockedExecutableExtensions = setOf(
        "sh", "bash", "bat", "cmd", "com", "exe", "msi", "scr", "pif", "vbs", "js", "jse", "ps1", "dex", "so"
    )

    fun sanitizeFileName(rawName: String): String {
        val withoutBidi = bidiControlRegex.replace(rawName, "")
        val normalized = withoutBidi.replace('\\', '/')
        val base = normalized.substringAfterLast('/').trim()
        var cleaned = illegalFilenameRegex.replace(base, "_").trimStart('.').trim()
        val stem = cleaned.substringBeforeLast('.', cleaned).uppercase()
        if (stem in reservedNames) {
            cleaned = "file_$cleaned"
        }
        val truncated = cleaned.take(180)
        return truncated.ifBlank { "received_file_${System.currentTimeMillis()}" }
    }

    fun isValidIpv4(ip: String): Boolean = ipv4Regex.matches(ip.trim())

    fun isValidPort(port: Int): Boolean = port in 1..65535

    fun validateExtensionAndMime(fileName: String, mimeType: String): ValidationResult {
        val lowerName = fileName.lowercase()
        val ext = if ('.' in lowerName) lowerName.substringAfterLast('.') else ""
        val lowerMime = mimeType.lowercase().trim()

        if (lowerName.contains('\u0000') || lowerName.contains("..")) {
            return ValidationResult(false, "Unsafe filename sequence detected")
        }
        if (ext in blockedExecutableExtensions) {
            return ValidationResult(false, "Executable extension .$ext is blocked for safety")
        }
        if (ext == "apk") {
            val allowedApkMime = lowerMime == "application/vnd.android.package-archive" ||
                lowerMime == "application/octet-stream" ||
                lowerMime == "application/zip" ||
                lowerMime.isEmpty()
            if (!allowedApkMime) {
                return ValidationResult(false, "MIME type $mimeType does not match .apk package")
            }
        }
        if (lowerMime.startsWith("image/") && ext in setOf("apk", "zip", "jar", "html", "htm", "svgz")) {
            return ValidationResult(false, "File extension .$ext contradicts image MIME type")
        }
        return ValidationResult(true)
    }

    fun isUntrustedPackageOrArchive(fileName: String, mimeType: String): Boolean {
        val ext = fileName.lowercase().substringAfterLast('.', "")
        val lowerMime = mimeType.lowercase()
        return ext in setOf("apk", "xapk", "apks", "zip", "jar", "rar", "7z") ||
            lowerMime == "application/vnd.android.package-archive" ||
            lowerMime.contains("zip")
    }

    fun validateUntrustedArchive(file: File, fileName: String): ValidationResult {
        val ext = fileName.lowercase().substringAfterLast('.', "")
        if (ext !in setOf("zip", "apk", "xapk", "apks", "jar")) {
            return ValidationResult(true)
        }
        if (!file.exists() || file.length() < 4L) {
            return ValidationResult(false, "Corrupt or empty archive")
        }
        val header = ByteArray(4)
        file.inputStream().use { it.read(header) }
        val validPk = header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            ((header[2] == 0x03.toByte() && header[3] == 0x04.toByte()) ||
                (header[2] == 0x05.toByte() && header[3] == 0x06.toByte()))
        if (!validPk) {
            return ValidationResult(false, "Invalid ZIP/APK magic header")
        }

        return try {
            ZipInputStream(file.inputStream().buffered()).use { zis ->
                var entries = 0
                var uncompressed = 0L
                var entry = zis.nextEntry
                while (entry != null) {
                    entries++
                    if (entries > MAX_ARCHIVE_ENTRIES) {
                        return ValidationResult(false, "Archive exceeds maximum entry count")
                    }
                    val name = entry.name
                    if (name.startsWith("/") || name.startsWith("\\") || name.contains("..") || name.contains('\u0000')) {
                        return ValidationResult(false, "Zip Slip path traversal detected: $name")
                    }
                    if (entry.size > 0) {
                        uncompressed += entry.size
                        if (uncompressed > MAX_ARCHIVE_UNCOMPRESSED_BYTES) {
                            return ValidationResult(false, "Archive uncompressed size exceeds safety limit")
                        }
                    }
                    entry = zis.nextEntry
                }
            }
            ValidationResult(true)
        } catch (_: Exception) {
            ValidationResult(false, "Archive inspection failed")
        }
    }

    fun computeSha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

object SensitiveDataMasker {
    private val ipv4Pattern = Regex("\\b((25[0-5]|2[0-4]\\d|[01]?\\d\\d?)\\.){3}(25[0-5]|2[0-4]\\d|[01]?\\d\\d?)\\b")
    private val internalPathPattern = Regex(
        "(file://)?(/data/(user/\\d+|data)/[^\\s'\"]+|/storage/emulated/\\d+/Android/data/[^\\s'\"]+|/data/local/tmp/[^\\s'\"]+)"
    )
    private val longHexPattern = Regex("\\b[a-fA-F0-9]{24,}\\b")
    private val tokenParamPattern = Regex(
        "(token|pairingToken|sessionToken|secret|key|password)\\s*[=:]\\s*[^\\s,;]+",
        RegexOption.IGNORE_CASE
    )

    fun maskIp(ip: String?): String {
        val trimmed = ip?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals("unknown", ignoreCase = true)) return "Local Peer"
        if (trimmed.contains("*")) return trimmed
        val parts = trimmed.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            return "${parts[0]}.***.***.${parts[3]}"
        }
        if (trimmed.contains(':')) {
            val v6 = trimmed.split(':').filter { it.isNotEmpty() }
            return if (v6.size >= 2) "${v6.first()}:****:${v6.last()}" else "****:****"
        }
        return "***.***.***"
    }

    fun maskSessionId(sessionId: String?): String {
        val cleaned = sessionId?.trim().orEmpty()
        if (cleaned.isEmpty()) return "s-ephem"
        return "s-••••${cleaned.takeLast(4).lowercase()}"
    }

    fun sanitizeErrorMessage(message: String?): String {
        val raw = message?.trim().orEmpty()
        if (raw.isEmpty()) return "Transfer interrupted"
        var sanitized = internalPathPattern.replace(raw, "[app-storage]")
        sanitized = tokenParamPattern.replace(sanitized) { "${it.groupValues[1]}=[REDACTED]" }
        sanitized = ipv4Pattern.replace(sanitized) { maskIp(it.value) }
        sanitized = longHexPattern.replace(sanitized, "[redacted]")
        return sanitized.take(160)
    }
}

class SecuritySessionManager {
    companion object {
        const val APPROVAL_TTL_MS = 65_000L
        const val ACTIVE_SESSION_TTL_MS = 30L * 60_000L
        const val PAIRING_TOKEN_TTL_MS = 15L * 60_000L
        const val REPLAY_WINDOW_MS = 5L * 60_000L
        const val MAX_CLOCK_SKEW_MS = 120_000L
        const val RATE_LIMIT_WINDOW_MS = 10_000L
        const val MAX_CONNECTIONS_PER_WINDOW = 60
    }

    data class SessionGrant(
        val sessionId: String,
        val sessionToken: String,
        val peerDeviceId: String,
        val peerIp: String,
        val expiresAtMs: Long
    )

    private val random = SecureRandom()
    private val seenNonces = ConcurrentHashMap<String, Long>()
    private val activeGrants = ConcurrentHashMap<String, SessionGrant>()
    private val issuedPairingTokens = ConcurrentHashMap<String, Long>()
    private val connectionAttemptsByIp = ConcurrentHashMap<String, MutableList<Long>>()

    private fun randomHex(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun generateSessionToken(): String = randomHex(32)

    fun generateLocalEphemeralFingerprint(): String = try {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"))
        val kp = kpg.generateKeyPair()
        val hash = MessageDigest.getInstance("SHA-256").digest(kp.public.encoded)
        hash.joinToString("") { "%02x".format(it) }
    } catch (_: Exception) {
        randomHex(32)
    }

    fun issuePairingToken(nowMs: Long = System.currentTimeMillis()): Pair<String, Long> {
        val token = generateSessionToken()
        val exp = nowMs + PAIRING_TOKEN_TTL_MS
        issuedPairingTokens[token] = exp
        pruneExpired(nowMs)
        return token to exp
    }

    fun registerApprovedSession(
        sessionId: String,
        sessionToken: String,
        peerDeviceId: String,
        peerIp: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (sessionId.isBlank() || sessionToken.length < 32) return
        activeGrants[sessionId] = SessionGrant(
            sessionId = sessionId,
            sessionToken = sessionToken,
            peerDeviceId = peerDeviceId,
            peerIp = peerIp,
            expiresAtMs = nowMs + ACTIVE_SESSION_TTL_MS
        )
    }

    fun validateActiveSession(
        sessionId: String,
        sessionToken: String,
        peerDeviceId: String,
        peerIp: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val grant = activeGrants[sessionId] ?: return false
        if (nowMs > grant.expiresAtMs) {
            activeGrants.remove(sessionId)
            return false
        }
        if (!constantTimeEquals(grant.sessionToken, sessionToken)) return false
        if (grant.peerDeviceId.isNotEmpty() && peerDeviceId.isNotEmpty() && grant.peerDeviceId != peerDeviceId) return false
        if (grant.peerIp.isNotEmpty() && peerIp.isNotEmpty() && grant.peerIp != peerIp) return false
        return true
    }

    fun revokeSession(sessionId: String) {
        activeGrants.remove(sessionId)
    }

    fun allowIncomingConnection(remoteIp: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val list = connectionAttemptsByIp.computeIfAbsent(remoteIp) { mutableListOf() }
        synchronized(list) {
            list.removeAll { nowMs - it > RATE_LIMIT_WINDOW_MS }
            if (list.size >= MAX_CONNECTIONS_PER_WINDOW) return false
            list.add(nowMs)
            return true
        }
    }

    fun validateAndRecordNonce(nonce: String, timestampMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (nonce.length < 16) return false
        if (abs(nowMs - timestampMs) > REPLAY_WINDOW_MS + MAX_CLOCK_SKEW_MS) return false
        pruneExpired(nowMs)
        return seenNonces.putIfAbsent(nonce, nowMs + REPLAY_WINDOW_MS) == null
    }

    private fun pruneExpired(nowMs: Long) {
        seenNonces.entries.removeIf { nowMs > it.value }
        activeGrants.entries.removeIf { nowMs > it.value.expiresAtMs }
        issuedPairingTokens.entries.removeIf { nowMs > it.value }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
        return diff == 0
    }
}

