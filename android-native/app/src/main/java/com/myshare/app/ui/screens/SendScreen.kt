package com.myshare.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myshare.app.model.FileCategory
import com.myshare.app.network.NetworkUtils
import com.myshare.app.ui.components.CustomTopBar
import com.myshare.app.ui.components.DeviceCard
import com.myshare.app.ui.components.EmptyStateView
import com.myshare.app.ui.components.FileCard
import com.myshare.app.ui.components.PrimaryButton
import com.myshare.app.ui.components.SecondaryButton
import com.myshare.app.ui.components.SectionHeader
import com.myshare.app.ui.components.TextShareDialog
import com.myshare.app.ui.theme.JetBrainsMonoFontFamily
import com.myshare.app.ui.theme.MyShareThemeTokens
import com.myshare.app.viewmodel.MyShareViewModel

@Composable
fun SendScreen(
    viewModel: MyShareViewModel,
    onNavigate: (String) -> Unit,
    onOpenManualIp: () -> Unit,
    onOpenHotspotGuide: () -> Unit,
    onOpenBrowserShare: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    val settings by viewModel.settings.collectAsState()
    val selectedFiles by viewModel.selectedFiles.collectAsState()
    val devices by viewModel.devices.collectAsState()
    val selectedDevice by viewModel.selectedDevice.collectAsState()
    val isBrowserShareActive by viewModel.isBrowserShareActive.collectAsState()

    var showTextDialog by remember { mutableStateOf(false) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var activeCategoryHint by remember { mutableStateOf<FileCategory?>(null) }

    val multiFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.addDocumentUris(uris, activeCategoryHint)
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) viewModel.addFolderTreeUri(treeUri)
    }

    val visibleDevices = remember(devices, favoritesOnly, settings.favoriteDeviceIds) {
        if (favoritesOnly) devices.filter { it.deviceId in settings.favoriteDeviceIds } else devices
    }
    val target = selectedDevice ?: visibleDevices.firstOrNull() ?: devices.firstOrNull()
    val totalBytes = remember(selectedFiles) { selectedFiles.sumOf { it.sizeBytes } }

    data class SelectionTile(val label: String, val icon: ImageVector, val onClick: () -> Unit)

    val tiles = listOf(
        SelectionTile("Photos", Icons.Rounded.Image) {
            activeCategoryHint = FileCategory.PHOTO
            multiFilePicker.launch(arrayOf("image/*"))
        },
        SelectionTile("Videos", Icons.Rounded.VideoFile) {
            activeCategoryHint = FileCategory.VIDEO
            multiFilePicker.launch(arrayOf("video/*"))
        },
        SelectionTile("Music", Icons.Rounded.AudioFile) {
            activeCategoryHint = FileCategory.AUDIO
            multiFilePicker.launch(arrayOf("audio/*"))
        },
        SelectionTile("Docs", Icons.Rounded.Description) {
            activeCategoryHint = FileCategory.DOCUMENT
            multiFilePicker.launch(arrayOf("application/pdf", "text/*", "application/msword", "application/vnd.openxmlformats-officedocument.*"))
        },
        SelectionTile("Text", Icons.Rounded.TextFields) { showTextDialog = true },
        SelectionTile("APK", Icons.Rounded.Inventory2) {
            activeCategoryHint = FileCategory.APK
            multiFilePicker.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
        },
        SelectionTile("Archive", Icons.Rounded.Archive) {
            activeCategoryHint = FileCategory.ARCHIVE
            multiFilePicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
        },
        SelectionTile("Folder", Icons.Rounded.Folder) { folderPicker.launch(null) },
        SelectionTile("Any file", Icons.AutoMirrored.Rounded.InsertDriveFile) {
            activeCategoryHint = null
            multiFilePicker.launch(arrayOf("*/*"))
        }
    )

    Column(modifier = Modifier.fillMaxSize().background(c.bg)) {
        CustomTopBar(
            title = "Send files",
            actions = {
                IconButton(onClick = { onNavigate("settings") }) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = c.textSecondary, modifier = Modifier.size(20.dp))
                }
            }
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SectionHeader(title = "Add items") }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tiles.chunked(3).forEach { rowTiles ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowTiles.forEach { tile ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = c.surface,
                                    border = BorderStroke(1.dp, c.border),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(72.dp)
                                        .clickable(onClick = tile.onClick)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(tile.icon, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
                                        Spacer(Modifier.height(4.dp))
                                        Text(tile.label, color = c.text, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Selected files (${selectedFiles.size})", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (selectedFiles.isNotEmpty()) {
                                    "Total ${NetworkUtils.formatBytes(totalBytes)}"
                                } else {
                                    "No files queued yet"
                                },
                                color = c.textSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp
                            )
                        }
                        if (selectedFiles.isNotEmpty()) {
                            TextButton(onClick = { viewModel.clearSelectedFiles() }) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
                                Text(" Clear", color = c.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }

            items(selectedFiles, key = { it.id }) { file ->
                FileCard(file = file, onRemove = { viewModel.removeSelectedFile(file.id) })
            }

            // Cross-platform Browser Share Button (works on iOS Safari, Windows, macOS without app install)
            item {
                SecondaryButton(
                    text = if (isBrowserShareActive) {
                        "Browser Share Active · View QR / Link"
                    } else {
                        "Share via Browser (iOS, Windows & macOS)"
                    },
                    leadingIcon = Icons.Rounded.Language,
                    enabled = selectedFiles.isNotEmpty(),
                    onClick = onOpenBrowserShare,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                )
            }

            item {
                SectionHeader(
                    title = "Nearby MyShare devices",
                    countBadge = if (visibleDevices.isNotEmpty()) visibleDevices.size else null,
                    trailingActions = {
                        IconButton(onClick = { viewModel.refreshDiscovery() }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh nearby devices", tint = c.textSecondary, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { onNavigate("qr_scanner") }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Scan QR to pair", tint = c.textSecondary, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = onOpenManualIp, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Hub, contentDescription = "Manual IP connection", tint = c.textSecondary, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { favoritesOnly = !favoritesOnly }, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = if (favoritesOnly) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Filter favorite devices",
                                tint = if (favoritesOnly) c.primary else c.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                )
            }

            if (visibleDevices.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Rounded.WifiTethering,
                        title = if (favoritesOnly) "No favorite devices found" else "No receiver selected yet",
                        subtitle = "Use Browser Share above for iPhone, Windows, or Mac, or pair with Android/Desktop apps"
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        TextButton(onClick = onOpenHotspotGuide) {
                            Text("Troubleshoot", color = c.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                items(visibleDevices, key = { it.deviceId }) { device ->
                    DeviceCard(
                        device = device,
                        isSelected = selectedDevice?.deviceId == device.deviceId,
                        isFavorite = device.deviceId in settings.favoriteDeviceIds,
                        onToggleFavorite = { viewModel.toggleFavoriteDevice(device.deviceId) },
                        onClick = { viewModel.selectDevice(device) }
                    )
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        TextButton(onClick = onOpenHotspotGuide) {
                            Text("Troubleshoot", color = c.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            item {
                val countLabel = if (selectedFiles.size == 1) "1 file" else "${selectedFiles.size} files"
                val buttonText = when {
                    selectedFiles.isEmpty() -> "Add files to begin"
                    target == null -> "Select a nearby device to send"
                    else -> "Send $countLabel to ${target.name}"
                }
                PrimaryButton(
                    text = buttonText,
                    leadingIcon = Icons.AutoMirrored.Rounded.Send,
                    enabled = selectedFiles.isNotEmpty() && target != null,
                    onClick = {
                        if (target != null) {
                            viewModel.startSendingToDevice(target) { onNavigate("transfer") }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                )
            }
        }
    }

    if (showTextDialog) {
        TextShareDialog(
            onDismiss = { showTextDialog = false },
            onAddText = { title, body -> viewModel.addTextSnippet(title, body) }
        )
    }
}

