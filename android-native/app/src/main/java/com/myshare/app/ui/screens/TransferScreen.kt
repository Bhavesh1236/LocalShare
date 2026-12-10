package com.myshare.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myshare.app.model.TransferDirection
import com.myshare.app.model.TransferStatus
import com.myshare.app.network.NetworkUtils
import com.myshare.app.security.SensitiveDataMasker
import com.myshare.app.ui.components.CustomTopBar
import com.myshare.app.ui.components.EmptyStateView
import com.myshare.app.ui.components.PrimaryButton
import com.myshare.app.ui.components.SecondaryButton
import com.myshare.app.ui.components.SectionHeader
import com.myshare.app.ui.components.StatusPill
import com.myshare.app.ui.theme.JetBrainsMonoFontFamily
import com.myshare.app.ui.theme.MyShareThemeTokens
import com.myshare.app.ui.theme.SpaceGroteskFontFamily
import com.myshare.app.viewmodel.MyShareViewModel

@Composable
fun TransferScreen(
    viewModel: MyShareViewModel,
    onBack: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    val session by viewModel.activeSession.collectAsState()

    val topTitle = when (session?.direction) {
        TransferDirection.SENDING -> "Sending files"
        TransferDirection.RECEIVING -> "Receiving files"
        null -> "Transfer"
    }
    val topSubtitle = session?.let { "${it.peerName} · ${SensitiveDataMasker.maskIp(it.peerIp)}" }

    Column(modifier = Modifier.fillMaxSize().background(c.bg)) {
        CustomTopBar(title = topTitle, subtitle = topSubtitle, onBack = onBack)

        if (session == null) {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                EmptyStateView(
                    icon = Icons.Rounded.SwapVert,
                    title = "No active transfer",
                    subtitle = "Select a device or use Browser Share to transfer files"
                ) {
                    PrimaryButton(text = "Go back", onClick = onBack)
                }
            }
            return
        }

        val active = session!!
        val progress = active.overallProgress
        val pct = (progress * 100f).toInt()
        val fileCountLabel = if (active.files.size == 1) "1 file" else "${active.files.size} files"
        val statusColor = when (active.status) {
            TransferStatus.COMPLETED -> c.success
            TransferStatus.FAILED, TransferStatus.REJECTED -> c.error
            TransferStatus.PAUSED, TransferStatus.CANCELED -> c.warning
            else -> c.primary
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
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
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(text = "Session ${SensitiveDataMasker.maskSessionId(active.sessionId)}")
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(c.successContainer)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.onSuccessContainer, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Local LAN", color = c.onSuccessContainer, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }

                        when (active.status) {
                            TransferStatus.COMPLETED -> {
                                Box(
                                    modifier = Modifier.size(96.dp).clip(CircleShape).background(c.successContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.success, modifier = Modifier.size(48.dp))
                                }
                                Text("Transfer complete", color = c.success, fontFamily = SpaceGroteskFontFamily, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "$fileCountLabel · ${NetworkUtils.formatBytes(active.totalBytes)} verified",
                                    color = c.textSecondary,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 13.sp
                                )
                            }

                            TransferStatus.FAILED, TransferStatus.REJECTED, TransferStatus.CANCELED -> {
                                Box(
                                    modifier = Modifier.size(96.dp).clip(CircleShape).background(c.errorContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = c.error, modifier = Modifier.size(48.dp))
                                }
                                Text(active.status.label, color = c.error, fontFamily = SpaceGroteskFontFamily, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                if (!active.errorMessage.isNullOrBlank()) {
                                    Text(SensitiveDataMasker.sanitizeErrorMessage(active.errorMessage), color = c.textSecondary, fontSize = 13.sp)
                                }
                            }

                            else -> {
                                Box(modifier = Modifier.size(144.dp), contentAlignment = Alignment.Center) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawArc(
                                            color = c.secondaryBtn,
                                            startAngle = -90f,
                                            sweepAngle = 360f,
                                            useCenter = false,
                                            style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                                        )
                                        drawArc(
                                            color = statusColor,
                                            startAngle = -90f,
                                            sweepAngle = 360f * progress,
                                            useCenter = false,
                                            style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("$pct%", color = c.text, fontFamily = JetBrainsMonoFontFamily, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                                        Text(active.status.label, color = c.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    }
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    MetricCol("Speed", NetworkUtils.formatSpeed(active.speedBytesPerSec))
                                    MetricCol("Remaining", NetworkUtils.formatEta(active.etaSeconds))
                                    MetricCol("Transferred", "${NetworkUtils.formatBytes(active.bytesTransferred)} / ${NetworkUtils.formatBytes(active.totalBytes)}")
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!active.isTerminal) {
                        if (active.direction == TransferDirection.SENDING) {
                            if (active.status == TransferStatus.PAUSED) {
                                PrimaryButton(
                                    text = "Resume",
                                    leadingIcon = Icons.Rounded.PlayArrow,
                                    onClick = { viewModel.resumeActiveTransfer() },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                )
                            } else if (active.status == TransferStatus.TRANSFERRING) {
                                SecondaryButton(
                                    text = "Pause",
                                    leadingIcon = Icons.Rounded.Pause,
                                    onClick = { viewModel.pauseActiveTransfer() },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                )
                            }
                        }
                        SecondaryButton(
                            text = "Cancel",
                            leadingIcon = Icons.Rounded.Cancel,
                            isErrorTone = true,
                            onClick = { viewModel.cancelActiveTransfer() },
                            modifier = Modifier.weight(1f).height(48.dp)
                        )
                    } else {
                        if (active.status == TransferStatus.FAILED && active.direction == TransferDirection.SENDING) {
                            SecondaryButton(
                                text = "Retry",
                                leadingIcon = Icons.Rounded.Refresh,
                                onClick = { viewModel.retryLastTransfer() },
                                modifier = Modifier.weight(1f).height(48.dp)
                            )
                        }
                        PrimaryButton(
                            text = "Done",
                            leadingIcon = Icons.Rounded.CheckCircle,
                            onClick = {
                                viewModel.clearActiveSession()
                                onBack()
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        )
                    }
                }
            }

            item { SectionHeader(title = "Files", countBadge = active.files.size) }

            items(active.files, key = { it.fileId }) { file ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(file.name, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            Text(NetworkUtils.formatBytes(file.sizeBytes), color = c.textSecondary, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp)
                        }
                        LinearProgressIndicator(
                            progress = { file.progressFraction },
                            color = c.primary,
                            trackColor = c.secondaryBtn,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp))
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = file.status.label,
                                color = if (file.status == TransferStatus.COMPLETED) c.success else c.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (file.status == TransferStatus.COMPLETED) FontWeight.Medium else FontWeight.Normal
                            )
                            if (file.status == TransferStatus.COMPLETED && file.sha256Actual.isNotEmpty()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = c.success, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("SHA-256 verified", color = c.success, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCol(label: String, value: String) {
    val c = MyShareThemeTokens.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = c.textSecondary, fontSize = 12.sp)
        Spacer(Modifier.height(2.dp))
        Text(value, color = c.text, fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

