package com.myshare.app.model

import android.net.Uri
import java.util.UUID

enum class DeviceType(val label: String) {
    PHONE("Android Phone"),
    TABLET("Tablet"),
    HOTSPOT("Hotspot Host"),
    WINDOWS("Windows PC"),
    MACOS("Mac"),
    IOS("iPhone / iPad"),
    DESKTOP("Computer"),
    UNKNOWN("Device")
}

enum class DiscoverySource(val label: String) {
    UDP("UDP LAN"),
    MDNS("NSD / mDNS"),
    QR_CODE("QR Paired"),
    MANUAL_IP("Manual IP"),
    BROWSER("Web Browser")
}

enum class PeerConnectionStatus(val label: String) {
    ONLINE("Ready"),
    VERIFYING("Verifying..."),
    CONNECTING("Connecting..."),
    UNREACHABLE("Unreachable")
}

enum class QrPairingMode(val label: String) {
    BROWSER("iOS / PC / Mac"),
    APP_PAIR("MyShare App")
}

data class DiscoveredDevice(
    val deviceId: String,
    val name: String,
    val shortCode: String,
    val ipAddress: String,
    val port: Int = 53317,
    val deviceType: DeviceType = DeviceType.PHONE,
    val discoverySource: DiscoverySource = DiscoverySource.MDNS,
    val status: PeerConnectionStatus = PeerConnectionStatus.ONLINE,
    val tlsEnabled: Boolean = true,
    val certFingerprint: String = "",
    val pairingToken: String = "",
    val isReceiving: Boolean = false,
    val lastSeenMs: Long = System.currentTimeMillis()
) {
    val platformBadge: String
        get() = when (deviceType) {
            DeviceType.PHONE -> if (name.contains("samsung", ignoreCase = true)) "Samsung" else "Android"
            DeviceType.TABLET -> "Tablet"
            DeviceType.HOTSPOT -> "Hotspot"
            DeviceType.WINDOWS -> "Windows"
            DeviceType.MACOS -> "macOS"
            DeviceType.IOS -> "iOS"
            DeviceType.DESKTOP -> "Computer"
            DeviceType.UNKNOWN -> "Device"
        }
}

enum class FileCategory(val label: String) {
    PHOTO("Photo"),
    VIDEO("Video"),
    AUDIO("Music"),
    DOCUMENT("Document"),
    APK("APK"),
    ARCHIVE("ZIP"),
    OTHER("File")
}

data class SelectedFileItem(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val category: FileCategory,
    val sha256: String = "",
    val inlineTextBytes: ByteArray? = null
) {
    val contentUri: Uri?
        get() = if (uriString.startsWith("content://") || uriString.startsWith("file://")) {
            Uri.parse(uriString)
        } else null
}

enum class TransferDirection(val label: String) {
    SENDING("Sent"),
    RECEIVING("Received")
}

enum class TransferStatus(val label: String) {
    PREPARING("Preparing"),
    AWAITING_APPROVAL("Waiting Approval"),
    TRANSFERRING("Transferring"),
    PAUSED("Paused"),
    VERIFYING("Verifying SHA-256"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELED("Canceled"),
    REJECTED("Rejected")
}

data class IncomingFileOffer(
    val fileId: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val sha256: String,
    val isUntrustedArchive: Boolean
)

data class IncomingTransferRequest(
    val sessionId: String,
    val sessionToken: String,
    val senderName: String,
    val senderDeviceId: String,
    val senderIp: String,
    val senderDeviceType: DeviceType,
    val tlsVerified: Boolean,
    val certFingerprint: String,
    val files: List<IncomingFileOffer>,
    val totalBytes: Long
)

data class FileTransferProgress(
    val fileId: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val bytesTransferred: Long = 0L,
    val status: TransferStatus = TransferStatus.PREPARING,
    val sha256Expected: String = "",
    val sha256Actual: String = "",
    val savedUri: String? = null,
    val errorMessage: String? = null
) {
    val progressFraction: Float
        get() = if (sizeBytes <= 0L) 1f else (bytesTransferred.toFloat() / sizeBytes.toFloat()).coerceIn(0f, 1f)
}

data class ActiveTransferSession(
    val sessionId: String,
    val direction: TransferDirection,
    val peerName: String,
    val peerIp: String,
    val peerPort: Int,
    val tlsActive: Boolean,
    val status: TransferStatus,
    val files: List<FileTransferProgress>,
    val totalBytes: Long,
    val bytesTransferred: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
    val startedAtMs: Long = System.currentTimeMillis(),
    val errorMessage: String? = null
) {
    val overallProgress: Float
        get() = if (totalBytes <= 0L) {
            if (status == TransferStatus.COMPLETED) 1f else 0f
        } else {
            (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        }

    val isTerminal: Boolean
        get() = status == TransferStatus.COMPLETED ||
            status == TransferStatus.FAILED ||
            status == TransferStatus.CANCELED ||
            status == TransferStatus.REJECTED
}

data class NetworkStatus(
    val isConnected: Boolean = false,
    val isWifi: Boolean = false,
    val isHotspotActive: Boolean = false,
    val localIp: String = "",
    val interfaceLabel: String = "Offline",
    val gatewayIp: String? = null
)

enum class ThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System")
}

data class UserSettings(
    val deviceName: String = "Android Phone",
    val deviceId: String = UUID.randomUUID().toString(),
    val shortCode: String = "100",
    val autoAccept: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val notificationsEnabled: Boolean = true,
    val tlsEnabled: Boolean = true,
    val requireTls: Boolean = true,
    val discoveryEnabled: Boolean = true,
    val customDownloadTreeUri: String? = null,
    val customDownloadLabel: String = "Downloads/MyShare",
    val serverPort: Int = 53317,
    val favoriteDeviceIds: Set<String> = emptySet()
)

data class TransferHistoryEntry(
    val id: String,
    val sessionId: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val direction: TransferDirection,
    val peerName: String,
    val peerIp: String,
    val status: String,
    val sha256: String,
    val savedUri: String?,
    val timestampMs: Long,
    val tlsEncrypted: Boolean
)

