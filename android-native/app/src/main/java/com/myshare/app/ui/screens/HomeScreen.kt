package com.myshare.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myshare.app.model.ThemeMode
import com.myshare.app.model.TransferDirection
import com.myshare.app.network.NetworkUtils
import com.myshare.app.ui.components.CompactThemeToggleChip
import com.myshare.app.ui.components.ConnectionStatusCard
import com.myshare.app.ui.components.DeviceCard
import com.myshare.app.ui.components.EmptyStateView
import com.myshare.app.ui.components.MyShareEmblem
import com.myshare.app.ui.components.SecondaryButton
import com.myshare.app.ui.components.SectionHeader
import com.myshare.app.ui.components.StatusPill
import com.myshare.app.ui.components.TransferProgressCard
import com.myshare.app.ui.theme.JetBrainsMonoFontFamily
import com.myshare.app.ui.theme.MyShareThemeTokens
import com.myshare.app.ui.theme.SpaceGroteskFontFamily
import com.myshare.app.viewmodel.MyShareViewModel

@Composable
fun HomeScreen(
    viewModel: MyShareViewModel,
    onNavigate: (String) -> Unit,
    onOpenManualIp: () -> Unit,
    onOpenHotspotGuide: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    val settings by viewModel.settings.collectAsState()
    val networkStatus by viewModel.networkStatus.collectAsState()
    val isReceiving by viewModel.isReceiving.collectAsState()
    val devices by viewModel.devices.collectAsState()
    val activeSession by viewModel.activeSession.collectAsState()
    val historyItems by viewModel.historyItems.collectAsState()

    val cycleTheme: () -> Unit = {
        val next = when (settings.themeMode) {
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.SYSTEM
            ThemeMode.SYSTEM -> ThemeMode.LIGHT
        }
        viewModel.setThemeMode(next)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MyShareEmblem(isPulsing = isReceiving, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MyShare",
                        color = c.text,
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = settings.deviceName,
                            color = c.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        StatusPill(text = "#${settings.shortCode}")
                    }
                }
                CompactThemeToggleChip(themeMode = settings.themeMode, onToggle = cycleTheme)
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier
                        .size(40.dp)
                        .clickable { onNavigate("settings") }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = c.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        item {
            ConnectionStatusCard(
                networkStatus = networkStatus,
                listeningPort = settings.serverPort,
                tlsEnabled = settings.tlsEnabled,
                onOpenGuide = onOpenHotspotGuide
            )
        }

        if (activeSession != null) {
            item {
                TransferProgressCard(
                    session = activeSession!!,
                    onClick = { onNavigate("transfer") }
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PrimaryActionTile(
                    title = "Send",
                    subtitle = "Files, folders, text",
                    icon = Icons.AutoMirrored.Rounded.Send,
                    onClick = { onNavigate("send") },
                    modifier = Modifier.weight(1f)
                )
                ReceiveActionTile(
                    isReceiving = isReceiving,
                    subtitle = if (isReceiving) "Listening :${settings.serverPort}" else "iOS, PC, Mac & Android",
                    onClick = { onNavigate("receive") },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item { Spacer(Modifier.height(4.dp)) }

        item {
            SectionHeader(
                title = "Nearby devices",
                countBadge = if (devices.isNotEmpty()) devices.size else null,
                trailingActions = {
                    IconButton(onClick = { viewModel.refreshDiscovery() }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh discovery", tint = c.textSecondary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { onNavigate("qr_scanner") }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Scan QR to pair", tint = c.textSecondary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onOpenManualIp, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Hub, contentDescription = "Manual IP connection", tint = c.textSecondary, modifier = Modifier.size(20.dp))
                    }
                    TextButton(onClick = { onNavigate("discovery") }) {
                        Text("All", color = c.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            )
        }

        if (devices.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Rounded.Radar,
                    title = "Scanning local network",
                    subtitle = "Open MyShare on Android, Windows or Mac — or use Receive for iPhone browser sharing"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SecondaryButton(
                            text = "Scan QR",
                            leadingIcon = Icons.Rounded.QrCodeScanner,
                            onClick = { onNavigate("qr_scanner") },
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryButton(
                            text = "Manual IP",
                            leadingIcon = Icons.Rounded.Wifi,
                            onClick = onOpenManualIp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        } else {
            items(devices.take(4), key = { it.deviceId }) { device ->
                DeviceCard(
                    device = device,
                    isSelected = false,
                    isFavorite = device.deviceId in settings.favoriteDeviceIds,
                    onToggleFavorite = { viewModel.toggleFavoriteDevice(device.deviceId) },
                    onClick = {
                        viewModel.selectDevice(device)
                        onNavigate("send")
                    }
                )
            }
        }

        item { Spacer(Modifier.height(4.dp)) }

        item {
            SectionHeader(
                title = "Recent transfers",
                countBadge = if (historyItems.isNotEmpty()) historyItems.size else null,
                trailingActions = {
                    TextButton(onClick = { onNavigate("history") }) {
                        Text("See all", color = c.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            )
        }

        if (historyItems.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate("history") }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.secondaryBtn),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("No transfers yet", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("Completed LAN sessions appear here", color = c.textSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        } else {
            items(historyItems.take(3), key = { it.id }) { entry ->
                val isReceived = entry.direction == TransferDirection.RECEIVING
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate("history") }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.secondaryBtn),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isReceived) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                                contentDescription = null,
                                tint = c.textSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.fileName, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${if (isReceived) "From" else "To"} ${entry.peerName} · ${NetworkUtils.formatBytes(entry.sizeBytes)}",
                                color = c.textSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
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

@Composable
private fun PrimaryActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MyShareThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = c.heroSend,
        modifier = modifier
            .heightIn(min = 120.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.primaryBtnFg.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = c.primaryBtnFg, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.height(10.dp))
            Column {
                Text(title, color = c.primaryBtnFg, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = c.primaryBtnFg.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ReceiveActionTile(
    isReceiving: Boolean,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MyShareThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isReceiving) c.cardElevated else c.heroReceive,
        border = BorderStroke(1.dp, if (isReceiving) c.primary else c.border),
        modifier = modifier
            .heightIn(min = 120.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.secondaryBtn),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, tint = c.primary, modifier = Modifier.size(24.dp))
                }
                if (isReceiving) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(c.success)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Column {
                Text("Receive", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = c.textSecondary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

