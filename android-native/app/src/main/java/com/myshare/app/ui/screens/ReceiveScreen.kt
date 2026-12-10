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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.QrCode
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myshare.app.model.QrPairingMode
import com.myshare.app.model.TransferDirection
import com.myshare.app.security.SensitiveDataMasker
import com.myshare.app.ui.components.CustomTopBar
import com.myshare.app.ui.components.DeviceCard
import com.myshare.app.ui.components.MyShareEmblem
import com.myshare.app.ui.components.PrimaryButton
import com.myshare.app.ui.components.QRCodeCard
import com.myshare.app.ui.components.SecondaryButton
import com.myshare.app.ui.components.SectionHeader
import com.myshare.app.ui.components.StatusPill
import com.myshare.app.ui.components.StatusPillTone
import com.myshare.app.ui.components.TransferProgressCard
import com.myshare.app.ui.theme.JetBrainsMonoFontFamily
import com.myshare.app.ui.theme.MyShareThemeTokens
import com.myshare.app.ui.theme.SpaceGroteskFontFamily
import com.myshare.app.viewmodel.MyShareViewModel

@Composable
fun ReceiveScreen(
    viewModel: MyShareViewModel,
    onNavigate: (String) -> Unit,
    onOpenHotspotGuide: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    val settings by viewModel.settings.collectAsState()
    val networkStatus by viewModel.networkStatus.collectAsState()
    val isReceiving by viewModel.isReceiving.collectAsState()
    val devices by viewModel.devices.collectAsState()
    val activeSession by viewModel.activeSession.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset > 0) {
            listState.scrollToItem(0)
        }
    }

    var showInlineQr by remember { mutableStateOf(true) }
    var qrMode by remember { mutableStateOf(QrPairingMode.BROWSER) }
    var revealLocalIp by remember { mutableStateOf(false) }
    val browserUrl = remember(networkStatus.localIp, settings.serverPort) {
        viewModel.buildBrowserShareUrl()
    }
    val qrUri = remember(showInlineQr, qrMode, isReceiving, networkStatus.localIp, settings.serverPort) {
        if (!showInlineQr) ""
        else if (qrMode == QrPairingMode.BROWSER) browserUrl else viewModel.buildQrPairingUri()
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg)) {
        CustomTopBar(
            title = "Receive",
            actions = {
                IconButton(onClick = { onNavigate("history") }) {
                    Icon(Icons.Rounded.History, contentDescription = "Transfer History", tint = c.textSecondary, modifier = Modifier.size(20.dp))
                }
            }
        )

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MyShareEmblem(isPulsing = isReceiving, size = 80.dp)

                        Text(
                            text = settings.deviceName,
                            color = c.text,
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable(enabled = networkStatus.localIp.isNotEmpty()) {
                                revealLocalIp = !revealLocalIp
                            }
                        ) {
                            val ipText = if (networkStatus.localIp.isNotEmpty()) {
                                val displayed = if (revealLocalIp) networkStatus.localIp else SensitiveDataMasker.maskIp(networkStatus.localIp)
                                "#${settings.shortCode} · $displayed:${settings.serverPort}"
                            } else {
                                "#${settings.shortCode} · Port ${settings.serverPort}"
                            }
                            Text(
                                text = ipText,
                                color = c.primary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (networkStatus.localIp.isNotEmpty()) {
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = if (revealLocalIp) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle IP visibility",
                                    tint = c.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill(
                                text = if (isReceiving) "Listening on LAN" else "Receiver idle",
                                tone = if (isReceiving) StatusPillTone.SUCCESS else StatusPillTone.NEUTRAL
                            )
                            StatusPill(text = "Quick save: ${if (settings.autoAccept) "On" else "Off"}")
                        }

                        PrimaryButton(
                            text = if (isReceiving) "Stop receiving" else "Start receiving",
                            leadingIcon = if (isReceiving) Icons.Rounded.StopCircle else Icons.Rounded.Download,
                            isErrorVariant = isReceiving,
                            onClick = { if (isReceiving) viewModel.stopReceiving() else viewModel.startReceiving() },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SecondaryButton(
                                text = if (showInlineQr) "Hide QR" else "Show QR",
                                leadingIcon = Icons.Rounded.QrCode,
                                onClick = {
                                    if (!isReceiving) viewModel.startReceiving()
                                    showInlineQr = !showInlineQr
                                },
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
            }

            if (showInlineQr) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.secondaryBtn)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            QrPairingMode.entries.forEach { mode ->
                                val selected = qrMode == mode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) c.surface else Color.Transparent)
                                        .clickable { qrMode = mode },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = mode.label,
                                        color = if (selected) c.primary else c.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        QRCodeCard(
                            deviceName = settings.deviceName,
                            shortCode = settings.shortCode,
                            ipAddress = networkStatus.localIp,
                            port = settings.serverPort,
                            qrUri = qrUri,
                            subtitleNote = if (qrMode == QrPairingMode.BROWSER) browserUrl else null
                        )
                    }
                }
            }

            if (activeSession != null && activeSession!!.direction == TransferDirection.RECEIVING) {
                item {
                    TransferProgressCard(
                        session = activeSession!!,
                        onClick = { onNavigate("transfer") }
                    )
                }
            }

            item {
                SectionHeader(
                    title = "Nearby devices",
                    countBadge = if (devices.isNotEmpty()) devices.size else null,
                    trailingActions = {
                        IconButton(onClick = { viewModel.refreshDiscovery() }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh nearby devices", tint = c.textSecondary, modifier = Modifier.size(20.dp))
                        }
                    }
                )
            }

            if (devices.isEmpty()) {
                item {
                    Text("No nearby devices", color = c.textSecondary, fontSize = 12.sp)
                }
            } else {
                items(devices, key = { it.deviceId }) { device ->
                    DeviceCard(
                        device = device,
                        isSelected = false,
                        isFavorite = device.deviceId in settings.favoriteDeviceIds,
                        onToggleFavorite = { viewModel.toggleFavoriteDevice(device.deviceId) },
                        onClick = {}
                    )
                }
            }
        }
    }
}

