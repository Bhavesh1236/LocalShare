package com.myshare.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCode
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.myshare.app.model.IncomingTransferRequest
import com.myshare.app.model.NetworkStatus
import com.myshare.app.network.NetworkUtils
import com.myshare.app.security.FileSecurityValidator
import com.myshare.app.security.SensitiveDataMasker
import com.myshare.app.ui.theme.JetBrainsMonoFontFamily
import com.myshare.app.ui.theme.MyShareThemeTokens

@Composable
fun MyShareModalShell(
    onDismiss: () -> Unit,
    title: @Composable () -> Unit,
    footer: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val c = MyShareThemeTokens.colors
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = c.bgSecondary,
            border = BorderStroke(1.dp, c.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                title()
                Spacer(Modifier.size(12.dp))
                content()
                Spacer(Modifier.size(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    footer()
                }
            }
        }
    }
}

@Composable
fun ManualIpDialog(
    suggestedGatewayIp: String?,
    isProbing: Boolean,
    onDismiss: () -> Unit,
    onConnect: (String, String) -> Unit
) {
    val c = MyShareThemeTokens.colors
    var ip by remember(suggestedGatewayIp) { mutableStateOf(suggestedGatewayIp.orEmpty()) }
    var port by remember { mutableStateOf("53317") }
    var errorText by remember { mutableStateOf<String?>(null) }

    MyShareModalShell(
        onDismiss = { if (!isProbing) onDismiss() },
        title = {
            Text("Manual IP connection", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        },
        footer = {
            TextButton(onClick = onDismiss, enabled = !isProbing) {
                Text("Cancel", color = c.textSecondary, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.width(8.dp))
            PrimaryButton(
                text = if (isProbing) "Checking" else "Connect",
                isLoading = isProbing,
                onClick = {
                    val trimmed = ip.trim()
                    val parsedPort = port.trim().toIntOrNull() ?: -1
                    when {
                        !FileSecurityValidator.isValidIpv4(trimmed) ->
                            errorText = "Enter a valid IPv4 address such as 192.168.1.42"
                        !FileSecurityValidator.isValidPort(parsedPort) ->
                            errorText = "Port must be between 1 and 65535"
                        else -> onConnect(trimmed, parsedPort.toString())
                    }
                }
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Enter the receiver's local IPv4 address and port", color = c.textSecondary, fontSize = 13.sp)

            OutlinedTextField(
                value = ip,
                onValueChange = { ip = it; errorText = null },
                label = { Text("IPv4 address") },
                placeholder = { Text("192.168.43.1") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.surface,
                    unfocusedContainerColor = c.surface,
                    focusedBorderColor = c.primary,
                    unfocusedBorderColor = c.border
                ),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = port,
                onValueChange = { port = it.filter { ch -> ch.isDigit() }; errorText = null },
                label = { Text("Port") },
                placeholder = { Text("53317") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.surface,
                    unfocusedContainerColor = c.surface,
                    focusedBorderColor = c.primary,
                    unfocusedBorderColor = c.border
                ),
                modifier = Modifier.fillMaxWidth()
            )

            if (!suggestedGatewayIp.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.clickable { ip = suggestedGatewayIp }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.WifiTethering, contentDescription = null, tint = c.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Hotspot host: $suggestedGatewayIp", color = c.text, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            if (errorText != null) {
                Text(errorText!!, color = c.error, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun TextShareDialog(
    onDismiss: () -> Unit,
    onAddText: (String, String) -> Unit
) {
    val c = MyShareThemeTokens.colors
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }

    MyShareModalShell(
        onDismiss = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Description, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text("Send text note", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        footer = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = c.textSecondary, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.width(8.dp))
            PrimaryButton(
                text = "Add to queue",
                enabled = body.isNotBlank(),
                onClick = {
                    onAddText(title, body)
                    onDismiss()
                }
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(48) },
                label = { Text("Note name (optional)") },
                placeholder = { Text("quick_note") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("Message or link") },
                placeholder = { Text("Paste text or links") },
                minLines = 4,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun QrDisplayDialog(
    deviceName: String,
    shortCode: String,
    ipAddress: String,
    port: Int,
    qrUri: String,
    onDismiss: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    MyShareModalShell(
        onDismiss = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.QrCode, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text("Pair via QR code", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        footer = {
            PrimaryButton(text = "Close", onClick = onDismiss)
        }
    ) {
        QRCodeCard(
            deviceName = deviceName,
            shortCode = shortCode,
            ipAddress = ipAddress,
            port = port,
            qrUri = qrUri
        )
    }
}

@Composable
fun BrowserShareDialog(
    deviceName: String,
    shortCode: String,
    ipAddress: String,
    port: Int,
    shareUrl: String,
    fileCount: Int,
    totalBytes: Long,
    onStopSharing: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    MyShareModalShell(
        onDismiss = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Language, contentDescription = null, tint = c.primary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("iOS, Windows & macOS Share", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "$fileCount ${if (fileCount == 1) "file" else "files"} · ${NetworkUtils.formatBytes(totalBytes)}",
                        color = c.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        },
        footer = {
            TextButton(onClick = {
                onStopSharing()
                onDismiss()
            }) {
                Text("Stop", color = c.error, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.width(8.dp))
            PrimaryButton(text = "Done", onClick = onDismiss)
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Scan with iPhone/iPad Camera, or open this link in Safari, Chrome, or Edge on Windows or Mac (same Wi-Fi/Hotspot):",
                color = c.textSecondary,
                fontSize = 13.sp
            )
            QRCodeCard(
                deviceName = deviceName,
                shortCode = shortCode,
                ipAddress = ipAddress,
                port = port,
                qrUri = shareUrl,
                subtitleNote = shareUrl
            )
        }
    }
}

@Composable
fun HotspotGuideDialog(
    networkStatus: NetworkStatus,
    onDismiss: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    var revealIp by remember { mutableStateOf(false) }

    MyShareModalShell(
        onDismiss = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.WifiTethering, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text("Wi-Fi, hotspot & iOS/PC guide", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        footer = {
            PrimaryButton(text = "Done", onClick = onDismiss)
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text("Option 1 · Android, iOS, Windows & macOS", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Start Receive (or Share via Browser from Send), then open the shown http:// address or scan the QR code from iPhone Camera, Mac Safari, or Windows Chrome/Edge.",
                    color = c.textSecondary,
                    fontSize = 13.sp
                )
            }
            HorizontalDivider(color = c.divider)
            Column {
                Text("Option 2 · Direct mobile hotspot", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Enable Mobile Hotspot on one device, join it from your second phone, iPhone, Windows PC, or Mac, then open the link or pair by IP.",
                    color = c.textSecondary,
                    fontSize = 13.sp
                )
            }
            if (networkStatus.localIp.isNotBlank()) {
                val displayed = if (revealIp) networkStatus.localIp else SensitiveDataMasker.maskIp(networkStatus.localIp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surface)
                        .clickable { revealIp = !revealIp }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "This device IP: $displayed (${if (revealIp) "tap to mask" else "tap to reveal"})",
                        color = c.textSecondary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
fun IncomingTransferApprovalDialog(
    request: IncomingTransferRequest,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    MyShareModalShell(
        onDismiss = onReject,
        title = {
            Column {
                Text("Incoming file transfer", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "From ${request.senderName} (${SensitiveDataMasker.maskIp(request.senderIp)})",
                    color = c.textSecondary,
                    fontSize = 13.sp
                )
            }
        },
        footer = {
            SecondaryButton(
                text = "Reject",
                leadingIcon = Icons.Rounded.Close,
                isErrorTone = true,
                onClick = onReject
            )
            Spacer(Modifier.width(8.dp))
            PrimaryButton(
                text = "Accept",
                leadingIcon = Icons.Rounded.Check,
                onClick = onAccept
            )
        }
    ) {
        val fileCountText = if (request.files.size == 1) "1 file" else "${request.files.size} files"
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.successContainer)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = c.success,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Local Wi-Fi · $fileCountText · ${NetworkUtils.formatBytes(request.totalBytes)}",
                    color = c.onSuccessContainer,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            if (request.files.any { it.isUntrustedArchive }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.warningContainer)
                        .padding(10.dp)
                ) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = c.warning, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Contains APK or archive. Treated as untrusted; MyShare never auto-installs APKs",
                        color = c.onWarningContainer,
                        fontSize = 12.sp
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                request.files.forEach { file ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surface)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.InsertDriveFile, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(file.name, color = c.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${file.mimeType} • ${NetworkUtils.formatBytes(file.sizeBytes)}",
                                color = c.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

