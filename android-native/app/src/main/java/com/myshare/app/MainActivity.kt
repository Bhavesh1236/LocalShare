package com.myshare.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.myshare.app.ui.navigation.MyShareAppShell
import com.myshare.app.ui.theme.MyShareTheme
import com.myshare.app.viewmodel.MyShareViewModel
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val viewModel: MyShareViewModel by viewModels()
    private val pendingDeepLink = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        captureDeepLink(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val deepLinkUri by pendingDeepLink.collectAsState()

            MyShareTheme(themeMode = settings.themeMode) {
                MyShareAppShell(
                    viewModel = viewModel,
                    deepLinkUri = deepLinkUri,
                    onDeepLinkConsumed = { pendingDeepLink.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureDeepLink(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshNetworkStatus()
    }

    private fun captureDeepLink(intent: Intent?) {
        val dataString = intent?.dataString
        if (!dataString.isNullOrBlank() && dataString.startsWith("myshare://")) {
            pendingDeepLink.value = dataString
        }
    }
}

