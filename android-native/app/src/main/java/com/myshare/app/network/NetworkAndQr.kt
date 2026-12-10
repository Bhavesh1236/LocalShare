package com.myshare.app.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.myshare.app.model.DeviceType
import com.myshare.app.model.DiscoveredDevice
import com.myshare.app.model.DiscoverySource
import com.myshare.app.model.FileCategory
import com.myshare.app.model.NetworkStatus
import com.myshare.app.model.PeerConnectionStatus
import com.myshare.app.security.FileSecurityValidator
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow

object NetworkUtils {
    const val DEFAULT_TCP_PORT = 53317
    const val DEFAULT_UDP_PORT = 53318
    const val CHUNK_SIZE = 64 * 1024

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "${bytes.coerceAtLeast(0L)} B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        val exp = (floor(ln(bytes.toDouble()) / ln(1024.0)).toInt()).coerceIn(1, units.size)
        val value = bytes.toDouble() / 1024.0.pow(exp.toDouble())
        return String.format("%.1f %s", value, units[exp - 1])
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 KB/s"
        return "${formatBytes(bytesPerSec)}/s"
    }

    fun formatEta(seconds: Long): String {
        if (seconds < 0L) return "--"
        if (seconds < 60L) return "${seconds}s left"
        val mins = seconds / 60L
        val secs = seconds % 60L
        if (mins < 60L) return "${mins}m ${secs}s left"
        val hrs = mins / 60L
        val remMins = mins % 60L
        return "${hrs}h ${remMins}m left"
    }

    fun detectOwnDeviceType(context: Context): DeviceType {
        val smallestWidthDp = context.resources.configuration.smallestScreenWidthDp
        return if (smallestWidthDp >= 600) DeviceType.TABLET else DeviceType.PHONE
    }

    fun getCurrentNetworkStatus(): NetworkStatus {
        return try {
            var bestIp = ""
            var interfaceLabel = "Offline"
            var isHotspot = false
            var gatewayIp: String? = null

            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return NetworkStatus()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                val rawName = iface.name.orEmpty()
                val lower = rawName.lowercase()
                for (addr in iface.inetAddresses) {
                    if (addr !is Inet4Address || addr.isLoopbackAddress) continue
                    val ip = addr.hostAddress.orEmpty()
                    if (ip.isEmpty()) continue
                    val looksHotspot = lower.startsWith("ap") ||
                        lower.startsWith("swlan") ||
                        lower.contains("rndis") ||
                        ip.startsWith("192.168.43.") ||
                        ip.startsWith("192.168.49.")
                    if (looksHotspot) {
                        bestIp = ip
                        isHotspot = true
                        interfaceLabel = "Hotspot ($rawName)"
                        gatewayIp = "${ip.substringBeforeLast('.')}.1"
                        break
                    } else if (lower.startsWith("wlan") || lower.startsWith("eth") || bestIp.isEmpty()) {
                        bestIp = ip
                        interfaceLabel = if (lower.startsWith("wlan")) "Wi-Fi ($rawName)" else "Local Network ($rawName)"
                        gatewayIp = "${ip.substringBeforeLast('.')}.1"
                    }
                }
                if (isHotspot) break
            }

            if (bestIp.isEmpty()) {
                NetworkStatus(isConnected = false, interfaceLabel = "Offline")
            } else {
                NetworkStatus(
                    isConnected = true,
                    isWifi = !isHotspot,
                    isHotspotActive = isHotspot,
                    localIp = bestIp,
                    interfaceLabel = interfaceLabel,
                    gatewayIp = gatewayIp
                )
            }
        } catch (_: Exception) {
            NetworkStatus(isConnected = false, interfaceLabel = "Offline")
        }
    }

    fun inferFileCategory(fileName: String, mimeType: String, hint: FileCategory? = null): FileCategory {
        if (hint != null) return hint
        val lowerName = fileName.lowercase()
        val lowerMime = mimeType.lowercase()
        return when {
            lowerName.endsWith(".apk") || lowerMime == "application/vnd.android.package-archive" -> FileCategory.APK
            lowerName.endsWith(".zip") || lowerName.endsWith(".rar") || lowerName.endsWith(".7z") ||
                lowerName.endsWith(".tar") || lowerName.endsWith(".gz") || lowerMime.contains("zip") -> FileCategory.ARCHIVE
            lowerMime.startsWith("image/") || lowerName.matches(Regex(".*\\.(png|jpe?g|gif|webp|bmp|svg|heic)$")) -> FileCategory.PHOTO
            lowerMime.startsWith("video/") || lowerName.matches(Regex(".*\\.(mp4|mov|mkv|webm|avi)$")) -> FileCategory.VIDEO
            lowerMime.startsWith("audio/") || lowerName.matches(Regex(".*\\.(mp3|wav|ogg|flac|m4a|aac)$")) -> FileCategory.AUDIO
            lowerMime.startsWith("text/") || lowerMime == "application/pdf" ||
                lowerName.matches(Regex(".*\\.(pdf|docx?|txt|md|csv|json|xlsx?|pptx?)$")) -> FileCategory.DOCUMENT
            else -> FileCategory.OTHER
        }
    }
}

object QrPairingCodec {
    fun encodeBrowserUrl(ip: String, port: Int): String = "http://$ip:$port"

    fun encodePairingUri(
        ip: String,
        port: Int,
        deviceName: String,
        deviceId: String,
        shortCode: String,
        tlsEnabled: Boolean,
        certFingerprint: String,
        pairingToken: String = "",
        expiresAtMs: Long = 0L
    ): String {
        val builder = Uri.Builder()
            .scheme("myshare")
            .authority("pair")
            .appendQueryParameter("ip", ip)
            .appendQueryParameter("port", port.toString())
            .appendQueryParameter("name", deviceName)
            .appendQueryParameter("id", deviceId)
            .appendQueryParameter("code", shortCode)
            .appendQueryParameter("tls", tlsEnabled.toString())
            .appendQueryParameter("fp", certFingerprint)
        if (pairingToken.isNotBlank()) builder.appendQueryParameter("token", pairingToken)
        if (expiresAtMs > 0L) builder.appendQueryParameter("exp", expiresAtMs.toString())
        return builder.build().toString()
    }

    fun isSupportedQrPayload(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.startsWith("myshare://pair") ||
            trimmed.startsWith("http://") ||
            trimmed.startsWith("https://")
    }

    fun parsePairingUri(raw: String, nowMs: Long = System.currentTimeMillis()): DiscoveredDevice? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 2048 || !isSupportedQrPayload(trimmed)) {
            return null
        }
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            val host = uri.host?.trim().orEmpty()
            val port = if (uri.port > 0) uri.port else NetworkUtils.DEFAULT_TCP_PORT
            if (!FileSecurityValidator.isValidIpv4(host) || !FileSecurityValidator.isValidPort(port)) return null
            return DiscoveredDevice(
                deviceId = "qr_$host:$port",
                name = "MyShare Peer",
                shortCode = "QR",
                ipAddress = host,
                port = port,
                deviceType = DeviceType.PHONE,
                discoverySource = DiscoverySource.QR_CODE,
                status = PeerConnectionStatus.VERIFYING,
                tlsEnabled = true,
                isReceiving = true,
                lastSeenMs = nowMs
            )
        }

        val ip = uri.getQueryParameter("ip")?.trim().orEmpty()
        val port = uri.getQueryParameter("port")?.toIntOrNull() ?: NetworkUtils.DEFAULT_TCP_PORT
        if (!FileSecurityValidator.isValidIpv4(ip) || !FileSecurityValidator.isValidPort(port)) return null

        val exp = uri.getQueryParameter("exp")?.toLongOrNull() ?: 0L
        if (exp > 0L && nowMs > exp) return null

        val rawName = uri.getQueryParameter("name")?.trim()?.take(32).orEmpty()
        val name = if (rawName.isNotEmpty()) FileSecurityValidator.sanitizeFileName(rawName) else "MyShare Peer"
        val id = uri.getQueryParameter("id")?.trim()?.take(64).orEmpty().ifEmpty { "qr_$ip:$port" }
        val code = uri.getQueryParameter("code")?.trim()?.take(6).orEmpty().ifEmpty { "QR" }
        val tlsEnabled = uri.getQueryParameter("tls")?.equals("true", ignoreCase = true) ?: true
        val fp = uri.getQueryParameter("fp")?.trim()?.take(128).orEmpty()
        val token = uri.getQueryParameter("token")?.trim()?.take(128).orEmpty()

        return DiscoveredDevice(
            deviceId = id,
            name = name,
            shortCode = code,
            ipAddress = ip,
            port = port,
            deviceType = DeviceType.PHONE,
            discoverySource = DiscoverySource.QR_CODE,
            status = PeerConnectionStatus.VERIFYING,
            tlsEnabled = tlsEnabled,
            certFingerprint = fp,
            pairingToken = token,
            isReceiving = true,
            lastSeenMs = nowMs
        )
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        if (content.isBlank()) return null
        return runCatching {
            val hints = mapOf(EncodeHintType.MARGIN to 1)
            val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            val darkColor = AndroidColor.parseColor("#132220")
            for (y in 0 until sizePx) {
                val offset = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[offset + x] = if (bitMatrix[x, y]) darkColor else AndroidColor.WHITE
                }
            }
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            }
        }.getOrNull()
    }
}

