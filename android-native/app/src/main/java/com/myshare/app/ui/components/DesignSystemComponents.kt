package com.myshare.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myshare.app.model.ActiveTransferSession
import com.myshare.app.model.DeviceType
import com.myshare.app.model.DiscoveredDevice
import com.myshare.app.model.FileCategory
import com.myshare.app.model.NetworkStatus
import com.myshare.app.model.PeerConnectionStatus
import com.myshare.app.model.SelectedFileItem
import com.myshare.app.model.ThemeMode
import com.myshare.app.model.TransferStatus
import com.myshare.app.network.NetworkUtils
import com.myshare.app.network.QrPairingCodec
import com.myshare.app.security.SensitiveDataMasker
import com.myshare.app.ui.theme.JetBrainsMonoFontFamily
import com.myshare.app.ui.theme.MyShareThemeTokens
import com.myshare.app.ui.theme.SpaceGroteskFontFamily

@Composable
fun MyShareEmblem(
    isPulsing: Boolean,
    size: Dp = 80.dp,
    modifier: Modifier = Modifier
) {
    val c = MyShareThemeTokens.colors
    val iconSize = if (isPulsing) size * 0.75f else size
    val radius = (iconSize * 0.25f).coerceAtLeast(8.dp)

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        if (isPulsing) {
            val transition = rememberInfiniteTransition(label = "msPulse")
            val scale1 by transition.animateFloat(
                initialValue = 0.8f,
                targetValue = 1.16f,
                animationSpec = infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Restart),
                label = "s1"
            )
            val alpha1 by transition.animateFloat(
                initialValue = 0.4f,
                targetValue = 0f,
                animationSpec = infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Restart),
                label = "a1"
            )
            val scale2 by transition.animateFloat(
                initialValue = 0.8f,
                targetValue = 1.16f,
                animationSpec = infiniteRepeatable(tween(2000, delayMillis = 1000, easing = FastOutSlowInEasing), RepeatMode.Restart),
                label = "s2"
            )
            val alpha2 by transition.animateFloat(
                initialValue = 0.4f,
                targetValue = 0f,
                animationSpec = infiniteRepeatable(tween(2000, delayMillis = 1000, easing = FastOutSlowInEasing), RepeatMode.Restart),
                label = "a2"
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .scale(scale1)
                    .border(1.dp, c.primary.copy(alpha = alpha1), CircleShape)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .scale(scale2)
                    .border(1.dp, c.primary.copy(alpha = alpha2), CircleShape)
            )
        }

        Box(
            modifier = Modifier
                .size(iconSize)
                .clip(RoundedCornerShape(radius))
                .background(c.primaryBtn),
            contentAlignment = Alignment.Center
        ) {
            val strokeColor = c.primaryBtnFg
            Canvas(modifier = Modifier.fillMaxSize(0.64f)) {
                val w = this.size.width
                val h = this.size.height
                val stroke = Stroke(width = (w * 0.13f).coerceAtLeast(2.2.dp.toPx()), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val topArrow = Path().apply {
                    moveTo(w * 0.1f, h * 0.34f)
                    lineTo(w * 0.88f, h * 0.34f)
                    lineTo(w * 0.66f, h * 0.12f)
                }
                val bottomArrow = Path().apply {
                    moveTo(w * 0.9f, h * 0.66f)
                    lineTo(w * 0.12f, h * 0.66f)
                    lineTo(w * 0.34f, h * 0.88f)
                }
                drawPath(topArrow, color = strokeColor, style = stroke)
                drawPath(bottomArrow, color = strokeColor, style = stroke)
            }
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    isErrorVariant: Boolean = false
) {
    val c = MyShareThemeTokens.colors
    val bg = when {
        !enabled -> c.secondaryBtn
        isErrorVariant -> Color(0xFFC73842)
        else -> c.primaryBtn
    }
    val fg = when {
        !enabled -> c.textDisabled
        isErrorVariant -> Color.White
        else -> c.primaryBtnFg
    }

    Button(
        onClick = onClick,
        enabled = enabled && !isLoading,
        shape = RoundedCornerShape(12.dp),
        border = if (!enabled) BorderStroke(1.dp, c.border) else null,
        colors = ButtonDefaults.buttonColors(
            containerColor = bg,
            contentColor = fg,
            disabledContainerColor = c.secondaryBtn,
            disabledContentColor = c.textDisabled
        ),
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = modifier.height(44.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = fg,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
        } else if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    isErrorTone: Boolean = false
) {
    val c = MyShareThemeTokens.colors
    val fg = when {
        !enabled -> c.textDisabled
        isErrorTone -> c.error
        else -> c.text
    }
    val iconTint = when {
        !enabled -> c.textDisabled
        isErrorTone -> c.error
        else -> c.textSecondary
    }

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, c.border),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = c.secondaryBtn,
            contentColor = fg,
            disabledContainerColor = c.secondaryBtn,
            disabledContentColor = c.textDisabled
        ),
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = modifier.height(44.dp)
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

enum class StatusPillTone { NEUTRAL, SUCCESS, SURFACE }

@Composable
fun StatusPill(
    text: String,
    tone: StatusPillTone = StatusPillTone.NEUTRAL,
    modifier: Modifier = Modifier
) {
    val c = MyShareThemeTokens.colors
    val bg = when (tone) {
        StatusPillTone.SUCCESS -> c.successContainer
        StatusPillTone.SURFACE -> c.surface
        StatusPillTone.NEUTRAL -> c.badgeBg
    }
    val fg = when (tone) {
        StatusPillTone.SUCCESS -> c.onSuccessContainer
        StatusPillTone.SURFACE -> c.textSecondary
        StatusPillTone.NEUTRAL -> c.badgeText
    }
    val borderMod = if (tone == StatusPillTone.SURFACE) {
        Modifier.border(1.dp, c.border, RoundedCornerShape(6.dp))
    } else Modifier

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .then(borderMod)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = fg,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

fun deviceTypeIcon(type: DeviceType): ImageVector = when (type) {
    DeviceType.PHONE -> Icons.Rounded.PhoneAndroid
    DeviceType.TABLET -> Icons.Rounded.TabletAndroid
    DeviceType.HOTSPOT -> Icons.Rounded.WifiTethering
    DeviceType.WINDOWS -> Icons.Rounded.Computer
    DeviceType.MACOS -> Icons.Rounded.LaptopMac
    DeviceType.IOS -> Icons.Rounded.PhoneIphone
    DeviceType.DESKTOP -> Icons.Rounded.Computer
    DeviceType.UNKNOWN -> Icons.Rounded.Devices
}

fun fileCategoryIcon(category: FileCategory): ImageVector = when (category) {
    FileCategory.PHOTO -> Icons.Rounded.Image
    FileCategory.VIDEO -> Icons.Rounded.VideoFile
    FileCategory.AUDIO -> Icons.Rounded.AudioFile
    FileCategory.DOCUMENT -> Icons.Rounded.Description
    FileCategory.APK -> Icons.Rounded.Inventory2
    FileCategory.ARCHIVE -> Icons.Rounded.Archive
    FileCategory.OTHER -> Icons.AutoMirrored.Rounded.InsertDriveFile
}

@Composable
fun ConnectionStatusCard(
    networkStatus: NetworkStatus,
    listeningPort: Int,
    tlsEnabled: Boolean,
    onOpenGuide: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    var showFullLocalIp by remember { mutableStateOf(false) }
    val connected = networkStatus.isConnected

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = c.surface,
        border = BorderStroke(1.dp, if (connected) c.border else c.error.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (connected) c.secondaryBtn else c.errorContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        !connected -> Icons.Rounded.WifiOff
                        networkStatus.isHotspotActive -> Icons.Rounded.WifiTethering
                        else -> Icons.Rounded.Wifi
                    },
                    contentDescription = null,
                    tint = if (connected) c.primary else c.onErrorContainer,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (connected) c.success else c.error)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (connected) networkStatus.interfaceLabel else "Offline · No Wi-Fi or hotspot",
                        color = c.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(4.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (connected && tlsEnabled) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "LAN security enabled",
                            tint = c.success,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    val subtitle = if (connected) {
                        val ip = if (showFullLocalIp) networkStatus.localIp else SensitiveDataMasker.maskIp(networkStatus.localIp)
                        "$ip:$listeningPort · LAN"
                    } else {
                        "Join same Wi-Fi or enable hotspot"
                    }
                    Text(
                        text = subtitle,
                        color = c.textSecondary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (connected && networkStatus.localIp.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = if (showFullLocalIp) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showFullLocalIp) "Hide local IP" else "Reveal local IP",
                            tint = c.textSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { showFullLocalIp = !showFullLocalIp }
                        )
                    }
                }
            }

            TextButton(onClick = onOpenGuide) {
                Text(
                    text = if (connected) "Guide" else "Setup",
                    color = c.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun DeviceCard(
    device: DiscoveredDevice,
    isSelected: Boolean,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    val statusDot = when (device.status) {
        PeerConnectionStatus.ONLINE -> c.success
        PeerConnectionStatus.VERIFYING, PeerConnectionStatus.CONNECTING -> c.warning
        PeerConnectionStatus.UNREACHABLE -> c.error
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) c.cardElevated else c.deviceCard,
        border = BorderStroke(1.dp, if (isSelected) c.primary else c.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) c.navPill else c.secondaryBtn),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = deviceTypeIcon(device.deviceType),
                    contentDescription = null,
                    tint = if (isSelected) c.primary else c.textSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = device.name,
                        color = c.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (device.tlsEnabled) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = "Verified peer",
                            tint = c.success,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (isSelected) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = c.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(text = "#${device.shortCode}")
                    Text(
                        text = "${device.platformBadge} · ${device.discoverySource.label}",
                        color = c.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(4.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusDot)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${device.status.label} · ${SensitiveDataMasker.maskIp(device.ipAddress)}",
                        color = c.textSecondary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isFavorite) "Remove favorite" else "Add to favorites",
                    tint = if (isFavorite) c.primary else c.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun FileCard(
    file: SelectedFileItem,
    onRemove: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.secondaryBtn),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = fileCategoryIcon(file.category),
                    contentDescription = null,
                    tint = c.textSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    color = c.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(text = file.category.label)
                    Text(
                        text = NetworkUtils.formatBytes(file.sizeBytes),
                        color = c.textSecondary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp
                    )
                }
            }

            IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Remove ${file.name}",
                    tint = c.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun TransferProgressCard(
    session: ActiveTransferSession,
    onClick: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    val progress = session.overallProgress
    val pct = (progress * 100f).toInt()
    val accent = when (session.status) {
        TransferStatus.COMPLETED -> c.success
        TransferStatus.FAILED, TransferStatus.REJECTED -> c.error
        TransferStatus.PAUSED, TransferStatus.CANCELED -> c.warning
        else -> c.primary
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawArc(
                            color = c.secondaryBtn,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = accent,
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    Text(
                        text = "$pct%",
                        color = accent,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${session.direction.label} · ${session.peerName}",
                        color = c.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${session.status.label} · ${NetworkUtils.formatSpeed(session.speedBytesPerSec)}",
                        color = c.textSecondary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (session.tlsActive) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = "Verified peer",
                        tint = c.success,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = "Details",
                    color = c.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(Modifier.height(12.dp))

            LinearProgressIndicator(
                progress = { progress },
                color = accent,
                trackColor = c.secondaryBtn,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    val c = MyShareThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.secondaryBtn),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(32.dp))
            }
            if (title.isNotEmpty()) {
                Text(
                    text = title,
                    color = c.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    text = subtitle,
                    color = c.textSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
            if (content != null) {
                Spacer(Modifier.height(4.dp))
                content()
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    countBadge: Int? = null,
    trailingActions: (@Composable RowScope.() -> Unit)? = null
) {
    val c = MyShareThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = title,
                color = c.text,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (countBadge != null) {
                Spacer(Modifier.width(8.dp))
                StatusPill(text = countBadge.toString())
            }
        }
        if (trailingActions != null) {
            Row(verticalAlignment = Alignment.CenterVertically, content = trailingActions)
        }
    }
}

@Composable
fun CustomTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null
) {
    val c = MyShareThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = c.text,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = c.text,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrEmpty()) {
                    Text(
                        text = subtitle,
                        color = c.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (actions != null) {
                Row(verticalAlignment = Alignment.CenterVertically, content = actions)
            }
        }
        HorizontalDivider(color = c.divider)
    }
}

@Composable
fun QRCodeCard(
    deviceName: String,
    shortCode: String,
    ipAddress: String,
    port: Int,
    qrUri: String,
    subtitleNote: String? = null
) {
    val c = MyShareThemeTokens.colors
    val bitmap = remember(qrUri) { QrPairingCodec.generateQrBitmap(qrUri, 512) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(200.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, c.border, RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "MyShare pairing QR code",
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(color = c.primary, strokeWidth = 2.dp)
                }
            }

            Text(
                text = "$deviceName · #$shortCode",
                color = c.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )

            StatusPill(
                text = if (!subtitleNote.isNullOrBlank()) {
                    subtitleNote
                } else if (ipAddress.isNotBlank()) {
                    "${SensitiveDataMasker.maskIp(ipAddress)}:$port"
                } else {
                    "Port $port · Connect Wi-Fi"
                }
            )
        }
    }
}

@Composable
fun ThemeSwitcher(
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit
) {
    val c = MyShareThemeTokens.colors
    val options = listOf(
        Triple(ThemeMode.LIGHT, "Light", Icons.Rounded.LightMode),
        Triple(ThemeMode.DARK, "Dark", Icons.Rounded.DarkMode),
        Triple(ThemeMode.SYSTEM, "System", Icons.Rounded.Devices)
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(c.secondaryBtn)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (mode, label, icon) ->
            val selected = themeMode == mode
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) c.surface else Color.Transparent)
                    .clickable { onThemeChange(mode) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) c.primary else c.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    color = if (selected) c.primary else c.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun CompactThemeToggleChip(
    themeMode: ThemeMode,
    onToggle: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    val icon = when (themeMode) {
        ThemeMode.LIGHT -> Icons.Rounded.LightMode
        ThemeMode.DARK -> Icons.Rounded.DarkMode
        ThemeMode.SYSTEM -> Icons.Rounded.Devices
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.border),
        modifier = Modifier
            .height(40.dp)
            .clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = "Switch theme", tint = c.textSecondary, modifier = Modifier.size(20.dp))
            Text(text = themeMode.label, color = c.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun CustomBottomNavigation(
    currentRoute: String,
    onSelect: (String) -> Unit
) {
    val c = MyShareThemeTokens.colors
    val items = listOf(
        Triple("home", "Home", Icons.Rounded.Home),
        Triple("send", "Send", Icons.AutoMirrored.Rounded.Send),
        Triple("receive", "Receive", Icons.Rounded.Download)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.navBg)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = c.divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            items.forEach { (route, label, icon) ->
                val selected = currentRoute == route
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(route) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .width(64.dp)
                            .height(32.dp)
                            .clip(CircleShape)
                            .background(if (selected) c.navPill else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (selected) c.primary else c.textSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = label,
                        color = if (selected) c.text else c.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                    )
                }
            }
        }
    }
}

@Composable
fun SnackbarBanner(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (message.isNullOrBlank()) return
    val c = MyShareThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = c.text,
        border = BorderStroke(1.dp, c.border),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                color = c.bg,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = c.bg, modifier = Modifier.size(20.dp))
            }
        }
    }
}

