package com.myshare.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.myshare.app.network.NetworkUtils
import com.myshare.app.ui.components.CustomTopBar
import com.myshare.app.ui.components.MyShareEmblem
import com.myshare.app.ui.components.MyShareModalShell
import com.myshare.app.ui.components.PrimaryButton
import com.myshare.app.ui.components.StatusPill
import com.myshare.app.ui.components.StatusPillTone
import com.myshare.app.ui.components.ThemeSwitcher
import com.myshare.app.ui.theme.JetBrainsMonoFontFamily
import com.myshare.app.ui.theme.MyShareThemeTokens
import com.myshare.app.viewmodel.MyShareViewModel

@Composable
fun SettingsScreen(
    viewModel: MyShareViewModel,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenHotspotGuide: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val tempCacheBytes by viewModel.tempCacheBytes.collectAsState()

    var showNameDialog by remember { mutableStateOf(false) }
    var draftName by remember(settings.deviceName) { mutableStateOf(settings.deviceName) }
    var showAutoAcceptWarning by remember { mutableStateOf(false) }
    var showDeleteTempDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showSecureTransferDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            val label = DocumentFile.fromTreeUri(context, treeUri)?.name ?: "Custom Folder"
            viewModel.setCustomDownloadFolder(treeUri, label)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setNotificationsEnabled(granted)
    }

    LaunchedEffect(Unit) {
        viewModel.refreshTempCacheSize()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
    ) {
        CustomTopBar(
            title = "Settings",
            onBack = onBack,
            actions = {
                IconButton(onClick = onOpenHistory) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = "Transfer History",
                        tint = c.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                SettingsSection(title = "Appearance") {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
                            Text("App theme", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                        ThemeSwitcher(
                            themeMode = settings.themeMode,
                            onThemeChange = { viewModel.setThemeMode(it) }
                        )
                    }
                }
            }

            item {
                SettingsSection(title = "Device & storage") {
                    SettingsClickableRow(
                        icon = Icons.Rounded.Badge,
                        title = "Device name",
                        subtitle = "${settings.deviceName} · #${settings.shortCode}",
                        onClick = {
                            draftName = settings.deviceName
                            showNameDialog = true
                        }
                    )
                    SettingsRowDivider()
                    SettingsClickableRow(
                        icon = Icons.Rounded.Folder,
                        title = "Download location",
                        subtitle = settings.customDownloadLabel,
                        onClick = { folderPickerLauncher.launch(null) },
                        trailing = if (settings.customDownloadTreeUri != null) {
                            {
                                TextButton(onClick = { viewModel.setCustomDownloadFolder(null, null) }) {
                                    Text("Reset", color = c.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        } else null
                    )
                }
            }

            item {
                SettingsSection(title = "Transfers") {
                    SettingsSwitchRow(
                        icon = Icons.Rounded.CheckCircleOutline,
                        title = "Auto-accept incoming files",
                        subtitle = "Ask before saving when turned off",
                        checked = settings.autoAccept,
                        onCheckedChange = { enable ->
                            if (enable && !settings.autoAccept) {
                                showAutoAcceptWarning = true
                            } else {
                                viewModel.setAutoAccept(false)
                            }
                        }
                    )
                    SettingsRowDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Notifications,
                        title = "Transfer notifications",
                        subtitle = "Show alerts for incoming files and progress",
                        checked = settings.notificationsEnabled,
                        onCheckedChange = { enable ->
                            if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    viewModel.setNotificationsEnabled(true)
                                } else {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            } else {
                                viewModel.setNotificationsEnabled(enable)
                            }
                        }
                    )
                }
            }

            item {
                SettingsSection(title = "Security & privacy") {
                    SettingsClickableRow(
                        icon = Icons.Rounded.Lock,
                        title = "Secure file verification",
                        subtitle = "Verify SHA-256 & block unsafe files",
                        onClick = { showSecureTransferDialog = true },
                        trailing = { StatusPill(text = "Active", tone = StatusPillTone.SUCCESS) }
                    )
                    SettingsRowDivider()
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Wifi,
                        title = "Nearby device discovery",
                        subtitle = "Find MyShare peers on Android, Windows & macOS",
                        checked = settings.discoveryEnabled,
                        onCheckedChange = { viewModel.setDiscoveryEnabled(it) }
                    )
                    SettingsRowDivider()
                    SettingsClickableRow(
                        icon = Icons.Rounded.DeleteSweep,
                        title = "Delete temporary files",
                        subtitle = "Remove incomplete transfer cache",
                        onClick = { showDeleteTempDialog = true }
                    )
                    SettingsRowDivider()
                    SettingsClickableRow(
                        icon = Icons.Rounded.DeleteOutline,
                        title = "Clear transfer history",
                        subtitle = "Delete locally stored transfer logs",
                        onClick = { showClearHistoryDialog = true }
                    )
                    SettingsRowDivider()
                    SettingsClickableRow(
                        icon = Icons.Rounded.Shield,
                        title = "Privacy policy",
                        subtitle = "How MyShare handles your data",
                        onClick = onOpenPrivacyPolicy,
                        trailing = {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
                        }
                    )
                }
            }

            item {
                SettingsSection(title = "Network & about") {
                    SettingsClickableRow(
                        icon = Icons.Rounded.Sensors,
                        title = "Wi-Fi, hotspot & iOS/PC guide",
                        subtitle = "Connect Android, iOS, Windows & macOS",
                        onClick = onOpenHotspotGuide,
                        trailing = {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
                        }
                    )
                    SettingsRowDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("MyShare version", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(2.dp))
                            Text("1.0.0", color = c.textSecondary, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp)
                        }
                    }
                    SettingsRowDivider()
                    SettingsClickableRow(
                        icon = Icons.Rounded.Share,
                        title = "About MyShare",
                        subtitle = "Cross-platform offline file sharing",
                        onClick = { showAboutDialog = true },
                        trailing = {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
                        }
                    )
                }
            }
        }
    }

    if (showNameDialog) {
        MyShareModalShell(
            onDismiss = { showNameDialog = false },
            title = { Text("Device Name", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            footer = {
                TextButton(onClick = { showNameDialog = false }) {
                    Text("Cancel", color = c.primary, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(8.dp))
                PrimaryButton(
                    text = "Save",
                    onClick = {
                        viewModel.updateDeviceName(draftName)
                        showNameDialog = false
                    }
                )
            }
        ) {
            OutlinedTextField(
                value = draftName,
                onValueChange = { draftName = it.take(32) },
                placeholder = { Text("Visible Name") },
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
        }
    }

    if (showAutoAcceptWarning) {
        MyShareModalShell(
            onDismiss = { showAutoAcceptWarning = false },
            title = { Text("Enable Auto-Accept?", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            footer = {
                TextButton(onClick = { showAutoAcceptWarning = false }) {
                    Text("Keep Prompt", color = c.primary, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(8.dp))
                PrimaryButton(
                    text = "Enable",
                    isErrorVariant = true,
                    onClick = {
                        viewModel.setAutoAccept(true)
                        showAutoAcceptWarning = false
                    }
                )
            }
        ) {
            Text(
                text = "When turned on, nearby peers or browsers on the same Wi-Fi or Hotspot can send files while Receive mode is active without asking first. Received apps are never installed automatically.",
                color = c.textSecondary,
                fontSize = 13.sp
            )
        }
    }

    if (showSecureTransferDialog) {
        MyShareModalShell(
            onDismiss = { showSecureTransferDialog = false },
            title = { Text("Secure File Transfer", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            footer = {
                PrimaryButton(text = "Got it", onClick = { showSecureTransferDialog = false })
            }
        ) {
            Text(
                text = "MyShare verifies every received file's SHA-256 digest, checks ZIP/APK archives against path traversal and size bombs, blocks dangerous executable extensions, and asks for your approval before saving incoming files.",
                color = c.textSecondary,
                fontSize = 13.sp
            )
        }
    }

    if (showDeleteTempDialog) {
        MyShareModalShell(
            onDismiss = { showDeleteTempDialog = false },
            title = { Text("Delete Temporary Files?", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            footer = {
                TextButton(onClick = { showDeleteTempDialog = false }) {
                    Text("Cancel", color = c.primary, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(8.dp))
                PrimaryButton(
                    text = "Delete",
                    onClick = {
                        viewModel.deleteTemporaryFiles()
                        showDeleteTempDialog = false
                    }
                )
            }
        ) {
            val sizeNote = if (tempCacheBytes > 0L) " (${NetworkUtils.formatBytes(tempCacheBytes)})" else ""
            Text(
                text = "Remove incomplete transfer files stored temporarily on this device$sizeNote? Saved files in your history will not be affected.",
                color = c.textSecondary,
                fontSize = 13.sp
            )
        }
    }

    if (showClearHistoryDialog) {
        MyShareModalShell(
            onDismiss = { showClearHistoryDialog = false },
            title = { Text("Clear Transfer History?", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            footer = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text("Cancel", color = c.primary, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(8.dp))
                PrimaryButton(
                    text = "Clear History",
                    isErrorVariant = true,
                    onClick = {
                        viewModel.clearHistory()
                        showClearHistoryDialog = false
                    }
                )
            }
        ) {
            Text(
                text = "This permanently deletes locally stored transfer records from MyShare.",
                color = c.textSecondary,
                fontSize = 13.sp
            )
        }
    }

    if (showAboutDialog) {
        MyShareModalShell(
            onDismiss = { showAboutDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MyShareEmblem(isPulsing = false, size = 40.dp)
                    Text("About MyShare", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            },
            footer = {
                PrimaryButton(text = "Close", onClick = { showAboutDialog = false })
            }
        ) {
            Text(
                text = "MyShare by Gonix Studio lets you send and receive photos, videos, music, documents, and folders offline over Wi-Fi or mobile hotspot across Android, iOS, Windows, and macOS — with zero cloud uploads or accounts.",
                color = c.textSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = MyShareThemeTokens.colors
    Column {
        Text(
            text = title,
            color = c.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        color = MyShareThemeTokens.colors.divider,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun SettingsClickableRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    val c = MyShareThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = c.textSecondary, fontSize = 12.sp)
        }
        trailing?.invoke()
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val c = MyShareThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = c.textSecondary, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = c.primaryBtn,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = c.border,
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

