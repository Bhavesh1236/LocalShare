package com.myshare.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myshare.app.model.TransferDirection
import com.myshare.app.model.TransferHistoryEntry
import com.myshare.app.network.NetworkUtils
import com.myshare.app.ui.components.CustomTopBar
import com.myshare.app.ui.components.EmptyStateView
import com.myshare.app.ui.components.MyShareModalShell
import com.myshare.app.ui.components.SecondaryButton
import com.myshare.app.ui.theme.JetBrainsMonoFontFamily
import com.myshare.app.ui.theme.MyShareThemeTokens
import com.myshare.app.viewmodel.MyShareViewModel
import java.text.DateFormat
import java.util.Date

private enum class HistoryFilter(val label: String) {
    ALL("All"),
    SENT("Sent"),
    RECEIVED("Received")
}

@Composable
fun HistoryScreen(
    viewModel: MyShareViewModel,
    onBack: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    val historyItems by viewModel.historyItems.collectAsState()
    var filter by remember { mutableStateOf(HistoryFilter.ALL) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val filtered = remember(historyItems, filter) {
        when (filter) {
            HistoryFilter.ALL -> historyItems
            HistoryFilter.SENT -> historyItems.filter { it.direction == TransferDirection.SENDING }
            HistoryFilter.RECEIVED -> historyItems.filter { it.direction == TransferDirection.RECEIVING }
        }
    }

    val dateFormatter = remember {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
    ) {
        CustomTopBar(
            title = "Transfer history",
            onBack = onBack,
            actions = if (historyItems.isNotEmpty()) {
                {
                    IconButton(onClick = { showClearConfirm = true }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Clear all history",
                            tint = c.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            } else null
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HistoryFilter.entries.forEach { option ->
                        val active = filter == option
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) c.navPill else c.surface)
                                .border(
                                    width = 1.dp,
                                    color = if (active) c.primary else c.border,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { filter = option }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = option.label,
                                color = if (active) c.primary else c.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Rounded.History,
                        title = "No transfer history",
                        subtitle = "Files exchanged with Android, iOS, Windows, or macOS are logged here"
                    )
                }
            } else {
                items(filtered, key = { it.id }) { item ->
                    HistoryItemCard(
                        item = item,
                        formattedDate = dateFormatter.format(Date(item.timestampMs)),
                        onOpen = { viewModel.openReceivedFile(item) },
                        onShare = { viewModel.shareReceivedFile(item) },
                        onDelete = { viewModel.deleteHistoryEntry(item.id) }
                    )
                }
            }
        }
    }

    if (showClearConfirm) {
        MyShareModalShell(
            onDismiss = { showClearConfirm = false },
            title = {
                Text(
                    text = "Clear Transfer History?",
                    color = c.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            },
            footer = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel", color = c.primary, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(8.dp))
                TextButton(
                    onClick = {
                        viewModel.clearHistory()
                        showClearConfirm = false
                    }
                ) {
                    Text("Clear All", color = c.error, fontWeight = FontWeight.SemiBold)
                }
            }
        ) {
            Text(
                text = "This removes transfer records from MyShare history. Your downloaded files remain untouched.",
                color = c.textSecondary,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun HistoryItemCard(
    item: TransferHistoryEntry,
    formattedDate: String,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    val isReceived = item.direction == TransferDirection.RECEIVING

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
            Row(verticalAlignment = Alignment.CenterVertically) {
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
                    Text(
                        text = item.fileName,
                        color = c.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${if (isReceived) "From" else "To"} ${item.peerName} · ${NetworkUtils.formatBytes(item.sizeBytes)}",
                        color = c.textSecondary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formattedDate,
                        color = c.textSecondary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp
                    )
                }

                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete history entry",
                        tint = c.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            HorizontalDivider(color = c.divider)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = c.success,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (item.sha256.isNotEmpty()) "SHA-256 verified" else "Local LAN OK",
                        color = c.success,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (!item.savedUri.isNullOrBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(
                            text = "Open",
                            leadingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                            onClick = onOpen,
                            modifier = Modifier.height(36.dp)
                        )
                        SecondaryButton(
                            text = "Share",
                            leadingIcon = Icons.Rounded.Share,
                            onClick = onShare,
                            modifier = Modifier.height(36.dp)
                        )
                    }
                }
            }
        }
    }
}

