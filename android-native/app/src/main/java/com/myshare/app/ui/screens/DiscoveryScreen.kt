package com.myshare.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.QrCode
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.myshare.app.ui.components.ConnectionStatusCard
import com.myshare.app.ui.components.CustomTopBar
import com.myshare.app.ui.components.DeviceCard
import com.myshare.app.ui.components.EmptyStateView
import com.myshare.app.ui.components.PrimaryButton
import com.myshare.app.ui.components.SecondaryButton
import com.myshare.app.ui.components.SectionHeader
import com.myshare.app.ui.theme.MyShareThemeTokens
import com.myshare.app.viewmodel.MyShareViewModel

@Composable
fun DiscoveryScreen(
    viewModel: MyShareViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
    onOpenManualIp: () -> Unit,
    onShowMyQr: () -> Unit,
    onOpenHotspotGuide: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    val settings by viewModel.settings.collectAsState()
    val networkStatus by viewModel.networkStatus.collectAsState()
    val devices by viewModel.devices.collectAsState()
    val selectedDevice by viewModel.selectedDevice.collectAsState()

    Column(modifier = Modifier.fillMaxSize().background(c.bg)) {
        CustomTopBar(
            title = "Device discovery",
            onBack = onBack,
            actions = {
                IconButton(onClick = { viewModel.refreshDiscovery() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh discovery", tint = c.textSecondary, modifier = Modifier.size(20.dp))
                }
            }
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ConnectionStatusCard(
                    networkStatus = networkStatus,
                    listeningPort = settings.serverPort,
                    tlsEnabled = settings.tlsEnabled,
                    onOpenGuide = onOpenHotspotGuide
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PrimaryButton(
                            text = "Scan QR",
                            leadingIcon = Icons.Rounded.QrCodeScanner,
                            onClick = { onNavigate("qr_scanner") },
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryButton(
                            text = "Browser QR",
                            leadingIcon = Icons.Rounded.QrCode,
                            onClick = onShowMyQr,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SecondaryButton(
                            text = "Manual IP",
                            leadingIcon = Icons.Rounded.Hub,
                            onClick = onOpenManualIp,
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryButton(
                            text = "Hotspot guide",
                            leadingIcon = Icons.Rounded.WifiTethering,
                            onClick = onOpenHotspotGuide,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item { SectionHeader(title = "Discovered devices", countBadge = devices.size) }

            if (devices.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Rounded.Radar,
                        title = "No devices discovered",
                        subtitle = "Run MyShare on Android, Windows or macOS on the same Wi-Fi, or open Browser QR on iPhone/PC/Mac"
                    )
                }
            } else {
                items(devices, key = { it.deviceId }) { device ->
                    DeviceCard(
                        device = device,
                        isSelected = selectedDevice?.deviceId == device.deviceId,
                        isFavorite = device.deviceId in settings.favoriteDeviceIds,
                        onToggleFavorite = { viewModel.toggleFavoriteDevice(device.deviceId) },
                        onClick = {
                            viewModel.selectDevice(device)
                            onNavigate("send")
                        }
                    )
                }
            }
        }
    }
}

