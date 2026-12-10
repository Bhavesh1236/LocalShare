package com.myshare.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.myshare.app.ui.components.BrowserShareDialog
import com.myshare.app.ui.components.CustomBottomNavigation
import com.myshare.app.ui.components.HotspotGuideDialog
import com.myshare.app.ui.components.IncomingTransferApprovalDialog
import com.myshare.app.ui.components.ManualIpDialog
import com.myshare.app.ui.components.MyShareEmblem
import com.myshare.app.ui.components.QrDisplayDialog
import com.myshare.app.ui.components.SnackbarBanner
import com.myshare.app.ui.screens.DiscoveryScreen
import com.myshare.app.ui.screens.HistoryScreen
import com.myshare.app.ui.screens.HomeScreen
import com.myshare.app.ui.screens.PrivacyPolicyScreen
import com.myshare.app.ui.screens.QrScannerScreen
import com.myshare.app.ui.screens.ReceiveScreen
import com.myshare.app.ui.screens.SendScreen
import com.myshare.app.ui.screens.SettingsScreen
import com.myshare.app.ui.screens.TransferScreen
import com.myshare.app.ui.theme.MyShareThemeTokens
import com.myshare.app.ui.theme.SpaceGroteskFontFamily
import com.myshare.app.viewmodel.MyShareViewModel
import kotlinx.coroutines.delay

object MyShareRoutes {
    const val HOME = "home"
    const val SEND = "send"
    const val RECEIVE = "receive"
    const val DISCOVERY = "discovery"
    const val TRANSFER = "transfer"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val PRIVACY_POLICY = "privacy_policy"
    const val QR_SCANNER = "qr_scanner"

    val TOP_LEVEL_TABS = setOf(HOME, SEND, RECEIVE)
}

@Composable
fun MyShareAppShell(
    viewModel: MyShareViewModel,
    deepLinkUri: String?,
    onDeepLinkConsumed: () -> Unit
) {
    val c = MyShareThemeTokens.colors
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: MyShareRoutes.HOME

    val settings by viewModel.settings.collectAsState()
    val networkStatus by viewModel.networkStatus.collectAsState()
    val incomingRequest by viewModel.incomingRequest.collectAsState()
    val isProbingManualIp by viewModel.isProbingManualIp.collectAsState()
    val bannerMessage by viewModel.statusBannerMessage.collectAsState()
    val selectedFiles by viewModel.selectedFiles.collectAsState()

    var showSplash by remember { mutableStateOf(true) }
    var showManualIpDialog by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
    var showBrowserShareDialog by remember { mutableStateOf(false) }
    var showHotspotGuide by remember { mutableStateOf(false) }
    var qrDialogUri by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        delay(600L)
        showSplash = false
    }

    LaunchedEffect(bannerMessage) {
        if (!bannerMessage.isNullOrBlank()) {
            delay(4000L)
            viewModel.dismissBannerMessage()
        }
    }

    LaunchedEffect(deepLinkUri) {
        if (!deepLinkUri.isNullOrBlank() && deepLinkUri.startsWith("myshare://")) {
            viewModel.handleScannedQrPayload(deepLinkUri) {
                navController.navigate(MyShareRoutes.SEND) {
                    launchSingleTop = true
                }
            }
            onDeepLinkConsumed()
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        if (route in MyShareRoutes.TOP_LEVEL_TABS) {
            navController.navigate(route) {
                popUpTo(MyShareRoutes.HOME) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        } else {
            navController.navigate(route) {
                launchSingleTop = true
            }
        }
    }

    val navigateBack: () -> Unit = {
        if (!navController.popBackStack()) {
            navigateTo(MyShareRoutes.HOME)
        }
    }

    BackHandler(enabled = showManualIpDialog || showQrDialog || showHotspotGuide || showBrowserShareDialog) {
        when {
            showManualIpDialog -> showManualIpDialog = false
            showQrDialog -> showQrDialog = false
            showBrowserShareDialog -> showBrowserShareDialog = false
            showHotspotGuide -> showHotspotGuide = false
        }
    }

    val showBottomBar = currentRoute in MyShareRoutes.TOP_LEVEL_TABS

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
    ) {
        Scaffold(
            containerColor = c.bg,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            bottomBar = {
                if (showBottomBar) {
                    CustomBottomNavigation(
                        currentRoute = currentRoute,
                        onSelect = navigateTo
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = MyShareRoutes.HOME,
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable(MyShareRoutes.HOME) {
                        HomeScreen(
                            viewModel = viewModel,
                            onNavigate = navigateTo,
                            onOpenManualIp = { showManualIpDialog = true },
                            onOpenHotspotGuide = { showHotspotGuide = true }
                        )
                    }

                    composable(MyShareRoutes.SEND) {
                        SendScreen(
                            viewModel = viewModel,
                            onNavigate = navigateTo,
                            onOpenManualIp = { showManualIpDialog = true },
                            onOpenHotspotGuide = { showHotspotGuide = true },
                            onOpenBrowserShare = {
                                if (viewModel.startBrowserShare()) {
                                    showBrowserShareDialog = true
                                }
                            }
                        )
                    }

                    composable(MyShareRoutes.RECEIVE) {
                        ReceiveScreen(
                            viewModel = viewModel,
                            onNavigate = navigateTo,
                            onOpenHotspotGuide = { showHotspotGuide = true }
                        )
                    }

                    composable(MyShareRoutes.DISCOVERY) {
                        DiscoveryScreen(
                            viewModel = viewModel,
                            onBack = navigateBack,
                            onNavigate = navigateTo,
                            onOpenManualIp = { showManualIpDialog = true },
                            onShowMyQr = {
                                qrDialogUri = viewModel.buildBrowserShareUrl()
                                showQrDialog = true
                            },
                            onOpenHotspotGuide = { showHotspotGuide = true }
                        )
                    }

                    composable(MyShareRoutes.TRANSFER) {
                        TransferScreen(
                            viewModel = viewModel,
                            onBack = navigateBack
                        )
                    }

                    composable(MyShareRoutes.HISTORY) {
                        HistoryScreen(
                            viewModel = viewModel,
                            onBack = navigateBack
                        )
                    }

                    composable(MyShareRoutes.SETTINGS) {
                        SettingsScreen(
                            viewModel = viewModel,
                            onBack = navigateBack,
                            onOpenHistory = { navigateTo(MyShareRoutes.HISTORY) },
                            onOpenPrivacyPolicy = { navigateTo(MyShareRoutes.PRIVACY_POLICY) },
                            onOpenHotspotGuide = { showHotspotGuide = true }
                        )
                    }

                    composable(MyShareRoutes.PRIVACY_POLICY) {
                        PrivacyPolicyScreen(
                            viewModel = viewModel,
                            onBack = navigateBack
                        )
                    }

                    composable(MyShareRoutes.QR_SCANNER) {
                        QrScannerScreen(
                            onQrDecoded = { payload ->
                                viewModel.handleScannedQrPayload(payload) {
                                    navigateTo(MyShareRoutes.SEND)
                                }
                                navigateBack()
                            },
                            onBack = navigateBack
                        )
                    }
                }

                SnackbarBanner(
                    message = bannerMessage,
                    onDismiss = { viewModel.dismissBannerMessage() },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                )
            }
        }

        if (showManualIpDialog) {
            ManualIpDialog(
                suggestedGatewayIp = networkStatus.gatewayIp,
                isProbing = isProbingManualIp,
                onDismiss = { showManualIpDialog = false },
                onConnect = { ip, port ->
                    viewModel.connectManualIp(ip, port) {
                        showManualIpDialog = false
                    }
                }
            )
        }

        if (showQrDialog) {
            QrDisplayDialog(
                deviceName = settings.deviceName,
                shortCode = settings.shortCode,
                ipAddress = networkStatus.localIp,
                port = settings.serverPort,
                qrUri = qrDialogUri.ifBlank { viewModel.buildBrowserShareUrl() },
                onDismiss = { showQrDialog = false }
            )
        }

        if (showBrowserShareDialog) {
            BrowserShareDialog(
                deviceName = settings.deviceName,
                shortCode = settings.shortCode,
                ipAddress = networkStatus.localIp,
                port = settings.serverPort,
                shareUrl = viewModel.buildBrowserShareUrl(),
                fileCount = selectedFiles.size,
                totalBytes = selectedFiles.sumOf { it.sizeBytes },
                onStopSharing = { viewModel.stopBrowserShare() },
                onDismiss = { showBrowserShareDialog = false }
            )
        }

        if (showHotspotGuide) {
            HotspotGuideDialog(
                networkStatus = networkStatus,
                onDismiss = { showHotspotGuide = false }
            )
        }

        incomingRequest?.let { req ->
            IncomingTransferApprovalDialog(
                request = req,
                onAccept = {
                    viewModel.respondToIncomingRequest(req.sessionId, accepted = true)
                    navigateTo(MyShareRoutes.TRANSFER)
                },
                onReject = {
                    viewModel.respondToIncomingRequest(req.sessionId, accepted = false)
                }
            )
        }

        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(260))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(c.bg),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    MyShareEmblem(isPulsing = false, size = 80.dp)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "MyShare",
                        color = c.text,
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Android · iOS · Windows · macOS",
                        color = c.textSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

