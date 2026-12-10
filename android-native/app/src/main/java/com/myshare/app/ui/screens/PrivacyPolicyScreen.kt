package com.myshare.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myshare.app.network.NetworkUtils
import com.myshare.app.ui.components.CustomTopBar
import com.myshare.app.ui.components.MyShareModalShell
import com.myshare.app.ui.components.PrimaryButton
import com.myshare.app.ui.components.SecondaryButton
import com.myshare.app.ui.components.StatusPill
import com.myshare.app.ui.components.StatusPillTone
import com.myshare.app.ui.theme.MyShareThemeTokens
import com.myshare.app.viewmodel.MyShareViewModel

private data class PolicySection(
    val number: Int,
    val title: String,
    val bullets: List<String>
)

private val POLICY_SECTIONS = listOf(
    PolicySection(
        1,
        "1. Overview",
        listOf(
            "MyShare is an offline peer-to-peer file-sharing utility by Gonix Studio designed to transfer files directly across Android, iOS, Windows, and macOS over your local Wi-Fi or mobile hotspot without cloud servers or user accounts."
        )
    ),
    PolicySection(
        2,
        "2. Data Accessed Locally",
        listOf(
            "Files, photos, videos, or folders you explicitly choose using Android's system file picker.",
            "Your editable device alias, pairing code, local Wi-Fi/hotspot IP address, and transfer history stored strictly on your device."
        )
    ),
    PolicySection(
        3,
        "3. Offline Local Network Transfers",
        listOf(
            "All discovery, native peer transfers, and cross-platform browser HTTP sharing occur strictly within your local network.",
            "No files, metadata, or diagnostics are transmitted to developer-operated cloud servers."
        )
    ),
    PolicySection(
        4,
        "4. Security & Verification",
        listOf(
            "Incoming transfers require manual approval unless Auto-Accept is explicitly enabled.",
            "Every received file is verified with SHA-256 digests, checked for Zip Slip path traversal, and dangerous executable extensions are blocked."
        )
    ),
    PolicySection(
        5,
        "5. Retention & Deletion",
        listOf(
            "Transfer history remains only on your device until you clear entries or clear history in Settings. Temporary cache files can be deleted anytime below."
        )
    )
)

@Composable
fun PrivacyPolicyScreen(
    viewModel: MyShareViewModel,
    onBack: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    val tempCacheBytes by viewModel.tempCacheBytes.collectAsState()
    var showDeleteTemp by remember { mutableStateOf(false) }
    var showClearHistory by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshTempCacheSize()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
    ) {
        CustomTopBar(
            title = "Privacy policy",
            subtitle = "Offline protection and local controls",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 40.dp),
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
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = c.success, modifier = Modifier.size(24.dp))
                            Text("Privacy Policy · MyShare", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        }
                        Text("Gonix Studio · Local Offline Sharing", color = c.textSecondary, fontSize = 12.sp)
                        StatusPill(
                            text = "Offline-first · Zero cloud uploads",
                            tone = StatusPillTone.SUCCESS
                        )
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
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
                            Text("Local data controls", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SecondaryButton(
                                text = "Clean (${NetworkUtils.formatBytes(tempCacheBytes)})",
                                leadingIcon = Icons.Rounded.DeleteSweep,
                                onClick = { showDeleteTemp = true },
                                modifier = Modifier.weight(1f)
                            )
                            SecondaryButton(
                                text = "Clear history",
                                leadingIcon = Icons.Rounded.DeleteOutline,
                                isErrorTone = true,
                                onClick = { showClearHistory = true },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            items(POLICY_SECTIONS, key = { it.number }) { sec ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(sec.title, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        sec.bullets.forEach { bullet ->
                            Text(
                                text = "· $bullet",
                                color = c.textSecondary,
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteTemp) {
        MyShareModalShell(
            onDismiss = { showDeleteTemp = false },
            title = { Text("Delete Temporary Files?", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            footer = {
                TextButton(onClick = { showDeleteTemp = false }) {
                    Text("Cancel", color = c.primary, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.size(8.dp))
                PrimaryButton(
                    text = "Delete",
                    onClick = {
                        viewModel.deleteTemporaryFiles()
                        showDeleteTemp = false
                    }
                )
            }
        ) {
            Text(
                text = "Remove incomplete temporary transfer files from this device?",
                color = c.textSecondary,
                fontSize = 13.sp
            )
        }
    }

    if (showClearHistory) {
        MyShareModalShell(
            onDismiss = { showClearHistory = false },
            title = { Text("Clear Transfer History?", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            footer = {
                TextButton(onClick = { showClearHistory = false }) {
                    Text("Cancel", color = c.primary, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.size(8.dp))
                PrimaryButton(
                    text = "Clear",
                    isErrorVariant = true,
                    onClick = {
                        viewModel.clearHistory()
                        showClearHistory = false
                    }
                )
            }
        ) {
            Text(
                text = "Delete all locally stored transfer records?",
                color = c.textSecondary,
                fontSize = 13.sp
            )
        }
    }
}

