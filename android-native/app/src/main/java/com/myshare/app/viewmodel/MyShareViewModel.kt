package com.myshare.app.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myshare.app.data.AppDatabase
import com.myshare.app.data.FileStorageHelper
import com.myshare.app.data.SettingsRepository
import com.myshare.app.data.TransferHistoryEntity
import com.myshare.app.model.ActiveTransferSession
import com.myshare.app.model.DiscoveredDevice
import com.myshare.app.model.DiscoverySource
import com.myshare.app.model.FileCategory
import com.myshare.app.model.IncomingTransferRequest
import com.myshare.app.model.NetworkStatus
import com.myshare.app.model.PeerConnectionStatus
import com.myshare.app.model.SelectedFileItem
import com.myshare.app.model.ThemeMode
import com.myshare.app.model.TransferHistoryEntry
import com.myshare.app.model.UserSettings
import com.myshare.app.network.DualProtocolTransferEngine
import com.myshare.app.network.LanDiscoveryEngine
import com.myshare.app.network.NetworkUtils
import com.myshare.app.network.QrPairingCodec
import com.myshare.app.security.FileSecurityValidator
import com.myshare.app.security.SecuritySessionManager
import com.myshare.app.security.SensitiveDataMasker
import com.myshare.app.service.MyShareTransferService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class MyShareViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val settingsRepo = SettingsRepository(appContext)
    private val historyDao = AppDatabase.getInstance(appContext).transferHistoryDao()
    private val storageHelper = FileStorageHelper(appContext)
    private val securityManager = SecuritySessionManager()

    val settings: StateFlow<UserSettings> = settingsRepo.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        UserSettings()
    )

    val historyItems: StateFlow<List<TransferHistoryEntry>> = historyDao.observeAll()
        .map { list -> list.map { it.toModel() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _networkStatus = MutableStateFlow(NetworkUtils.getCurrentNetworkStatus())
    val networkStatus: StateFlow<NetworkStatus> = _networkStatus.asStateFlow()

    private val _devices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val devices: StateFlow<List<DiscoveredDevice>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _isReceiving = MutableStateFlow(false)
    val isReceiving: StateFlow<Boolean> = _isReceiving.asStateFlow()

    private val _isBrowserShareActive = MutableStateFlow(false)
    val isBrowserShareActive: StateFlow<Boolean> = _isBrowserShareActive.asStateFlow()

    private val _selectedFiles = MutableStateFlow<List<SelectedFileItem>>(emptyList())
    val selectedFiles: StateFlow<List<SelectedFileItem>> = _selectedFiles.asStateFlow()

    private val _selectedDevice = MutableStateFlow<DiscoveredDevice?>(null)
    val selectedDevice: StateFlow<DiscoveredDevice?> = _selectedDevice.asStateFlow()

    private val _activeSession = MutableStateFlow<ActiveTransferSession?>(null)
    val activeSession: StateFlow<ActiveTransferSession?> = _activeSession.asStateFlow()

    private val _incomingRequest = MutableStateFlow<IncomingTransferRequest?>(null)
    val incomingRequest: StateFlow<IncomingTransferRequest?> = _incomingRequest.asStateFlow()

    private val _isProbingManualIp = MutableStateFlow(false)
    val isProbingManualIp: StateFlow<Boolean> = _isProbingManualIp.asStateFlow()

    private val _statusBannerMessage = MutableStateFlow<String?>(null)
    val statusBannerMessage: StateFlow<String?> = _statusBannerMessage.asStateFlow()

    private val _tempCacheBytes = MutableStateFlow(0L)
    val tempCacheBytes: StateFlow<Long> = _tempCacheBytes.asStateFlow()

    private var localCertFingerprint: String = securityManager.generateLocalEphemeralFingerprint()
    private var pendingApprovalDeferred: CompletableDeferred<Boolean>? = null
    private var lastTransfer: Pair<DiscoveredDevice, List<SelectedFileItem>>? = null

    private val discoveryEngine = LanDiscoveryEngine(
        context = appContext,
        scope = viewModelScope,
        onPeersChanged = { _devices.value = it }
    )

    private val transferEngine = DualProtocolTransferEngine(
        context = appContext,
        scope = viewModelScope,
        storageHelper = storageHelper,
        securityManager = securityManager,
        onSessionUpdate = { session ->
            _activeSession.value = session
            refreshTempCacheSize()
        },
        onIncomingRequest = { req, deferred ->
            pendingApprovalDeferred = deferred
            _incomingRequest.value = req
        },
        onHistoryRecorded = { entry ->
            viewModelScope.launch(Dispatchers.IO) {
                historyDao.insert(TransferHistoryEntity.fromModel(entry))
            }
        }
    )

    init {
        viewModelScope.launch {
            settingsRepo.ensureInitialized()
            refreshNetworkStatus()
            refreshTempCacheSize()
            discoveryEngine.start(
                settingsProvider = { settings.value },
                receivingProvider = { _isReceiving.value },
                fingerprintProvider = { localCertFingerprint }
            )
        }
    }

    fun refreshNetworkStatus() {
        _networkStatus.value = NetworkUtils.getCurrentNetworkStatus()
    }

    fun refreshDiscovery() {
        refreshNetworkStatus()
        _isScanning.value = true
        discoveryEngine.triggerImmediateAnnounce()
        viewModelScope.launch {
            delay(650L)
            _isScanning.value = false
        }
    }

    fun buildQrPairingUri(): String {
        val s = settings.value
        val ip = _networkStatus.value.localIp.ifBlank { "192.168.43.1" }
        val (token, exp) = securityManager.issuePairingToken()
        return QrPairingCodec.encodePairingUri(
            ip = ip,
            port = s.serverPort,
            deviceName = s.deviceName,
            deviceId = s.deviceId,
            shortCode = s.shortCode,
            tlsEnabled = true,
            certFingerprint = localCertFingerprint,
            pairingToken = token,
            expiresAtMs = exp
        )
    }

    fun buildBrowserShareUrl(): String {
        val s = settings.value
        val ip = _networkStatus.value.localIp.ifBlank { "192.168.43.1" }
        return QrPairingCodec.encodeBrowserUrl(ip, s.serverPort)
    }

    fun addDocumentUris(uris: List<Uri>, categoryHint: FileCategory? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val newItems = uris.mapNotNull { uri -> resolveUriToItem(uri, categoryHint) }
            val existing = _selectedFiles.value.map { it.uriString }.toSet()
            val merged = _selectedFiles.value + newItems.filter { it.uriString !in existing }
            _selectedFiles.value = merged
            if (_isBrowserShareActive.value) {
                transferEngine.updateSharedWebFiles(merged, securityManager.generateSessionToken())
            }
        }
    }

    fun addFolderTreeUri(treeUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val dir = DocumentFile.fromTreeUri(appContext, treeUri) ?: return@launch
            val items = mutableListOf<SelectedFileItem>()
            fun collect(node: DocumentFile) {
                if (items.size >= FileSecurityValidator.MAX_FILES_PER_SESSION) return
                if (node.isDirectory) {
                    node.listFiles().forEach { collect(it) }
                } else if (node.isFile) {
                    val name = FileSecurityValidator.sanitizeFileName(node.name ?: "file")
                    val mime = node.type ?: "application/octet-stream"
                    items += SelectedFileItem(
                        uriString = node.uri.toString(),
                        name = name,
                        sizeBytes = node.length().coerceAtLeast(0L),
                        mimeType = mime,
                        category = NetworkUtils.inferFileCategory(name, mime)
                    )
                }
            }
            collect(dir)
            val existing = _selectedFiles.value.map { it.uriString }.toSet()
            val merged = _selectedFiles.value + items.filter { it.uriString !in existing }
            _selectedFiles.value = merged
            if (_isBrowserShareActive.value) {
                transferEngine.updateSharedWebFiles(merged, securityManager.generateSessionToken())
            }
        }
    }

    fun addTextSnippet(title: String, body: String) {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) {
            _statusBannerMessage.value = "Enter text before adding."
            return
        }
        val base = title.trim().ifEmpty { "quick_note" }.removeSuffix(".txt")
        val cleanName = FileSecurityValidator.sanitizeFileName("$base.txt")
        val bytes = trimmed.toByteArray(Charsets.UTF_8)
        val item = SelectedFileItem(
            uriString = "text://$cleanName/${System.currentTimeMillis()}",
            name = cleanName,
            sizeBytes = bytes.size.toLong(),
            mimeType = "text/plain",
            category = FileCategory.DOCUMENT,
            inlineTextBytes = bytes
        )
        val merged = _selectedFiles.value + item
        _selectedFiles.value = merged
        if (_isBrowserShareActive.value) {
            transferEngine.updateSharedWebFiles(merged, securityManager.generateSessionToken())
        }
        _statusBannerMessage.value = "Added $cleanName to transfer queue."
    }

    fun removeSelectedFile(fileId: String) {
        val updated = _selectedFiles.value.filterNot { it.id == fileId }
        _selectedFiles.value = updated
        if (_isBrowserShareActive.value) {
            transferEngine.updateSharedWebFiles(updated, securityManager.generateSessionToken())
        }
    }

    fun clearSelectedFiles() {
        _selectedFiles.value = emptyList()
        if (_isBrowserShareActive.value) {
            transferEngine.updateSharedWebFiles(emptyList(), "")
            _isBrowserShareActive.value = false
        }
    }

    fun selectDevice(device: DiscoveredDevice?) {
        _selectedDevice.value = device
    }

    fun startReceiving() {
        refreshNetworkStatus()
        val wasReceiving = _isReceiving.value
        _isReceiving.value = true
        val port = settings.value.serverPort
        if (!wasReceiving) {
            transferEngine.startServer(
                port = port,
                settingsProvider = { settings.value },
                fingerprintProvider = { localCertFingerprint }
            )
            MyShareTransferService.start(
                appContext,
                "MyShare Active",
                "Listening on port $port for Android, iOS, Windows & macOS"
            )
        }
        refreshDiscovery()
    }

    fun startBrowserShare(): Boolean {
        val files = _selectedFiles.value
        if (files.isEmpty()) {
            _statusBannerMessage.value = "Add files first to share with iOS, Windows, or macOS."
            return false
        }
        transferEngine.updateSharedWebFiles(files, securityManager.generateSessionToken())
        _isBrowserShareActive.value = true
        startReceiving()
        return true
    }

    fun stopBrowserShare() {
        _isBrowserShareActive.value = false
        transferEngine.updateSharedWebFiles(emptyList(), "")
    }

    fun stopReceiving() {
        _isReceiving.value = false
        _isBrowserShareActive.value = false
        transferEngine.updateSharedWebFiles(emptyList(), "")
        transferEngine.stopServer()
        MyShareTransferService.stop(appContext)
        pendingApprovalDeferred?.complete(false)
        pendingApprovalDeferred = null
        _incomingRequest.value = null
    }

    fun respondToIncomingRequest(sessionId: String, accepted: Boolean) {
        if (!accepted) securityManager.revokeSession(sessionId)
        pendingApprovalDeferred?.complete(accepted)
        pendingApprovalDeferred = null
        if (_incomingRequest.value?.sessionId == sessionId) {
            _incomingRequest.value = null
        }
    }

    fun connectManualIp(ip: String, portText: String, onSuccess: (DiscoveredDevice) -> Unit = {}) {
        val port = portText.trim().toIntOrNull() ?: NetworkUtils.DEFAULT_TCP_PORT
        viewModelScope.launch {
            _isProbingManualIp.value = true
            val result = transferEngine.probePeer(ip.trim(), port)
            _isProbingManualIp.value = false
            result.onSuccess { peer ->
                discoveryEngine.upsertManualOrQrPeer(peer)
                _selectedDevice.value = peer
                _statusBannerMessage.value = "Connected to ${peer.name} (${SensitiveDataMasker.maskIp(peer.ipAddress)})"
                onSuccess(peer)
            }.onFailure { err ->
                _statusBannerMessage.value = SensitiveDataMasker.sanitizeErrorMessage(
                    err.message ?: "Unable to connect to ${SensitiveDataMasker.maskIp(ip)}:$port"
                )
            }
        }
    }

    fun handleScannedQrPayload(rawText: String, onPaired: (DiscoveredDevice) -> Unit = {}) {
        val parsed = QrPairingCodec.parsePairingUri(rawText)
        if (parsed == null) {
            _statusBannerMessage.value = "Invalid or expired MyShare QR code."
            return
        }
        if (settings.value.requireTls && !parsed.tlsEnabled) {
            _statusBannerMessage.value = "Encrypted transfer is required."
            return
        }
        viewModelScope.launch {
            val result = transferEngine.probePeer(parsed.ipAddress, parsed.port)
            result.onSuccess { probed ->
                if (parsed.certFingerprint.isNotEmpty() &&
                    probed.certFingerprint.isNotEmpty() &&
                    parsed.certFingerprint != probed.certFingerprint
                ) {
                    _statusBannerMessage.value = "Certificate fingerprint mismatch! Pairing aborted."
                    return@onSuccess
                }
                val merged = probed.copy(discoverySource = DiscoverySource.QR_CODE, status = PeerConnectionStatus.ONLINE)
                discoveryEngine.upsertManualOrQrPeer(merged)
                _selectedDevice.value = merged
                _statusBannerMessage.value = "Paired via QR with ${merged.name}"
                onPaired(merged)
            }.onFailure { err ->
                discoveryEngine.upsertManualOrQrPeer(parsed.copy(status = PeerConnectionStatus.UNREACHABLE))
                _statusBannerMessage.value = SensitiveDataMasker.sanitizeErrorMessage(
                    err.message ?: "QR peer unreachable on current network"
                )
            }
        }
    }

    fun startSendingToDevice(device: DiscoveredDevice, onStarted: () -> Unit = {}) {
        val files = _selectedFiles.value
        if (files.isEmpty()) {
            _statusBannerMessage.value = "Select at least one file before sending."
            return
        }
        if (files.size > FileSecurityValidator.MAX_FILES_PER_SESSION) {
            _statusBannerMessage.value = "Maximum ${FileSecurityValidator.MAX_FILES_PER_SESSION} files allowed per session."
            return
        }
        lastTransfer = device to files
        _selectedDevice.value = device
        onStarted()
        viewModelScope.launch {
            transferEngine.sendFilesToPeer(device, files, settings.value, localCertFingerprint)
        }
    }

    fun pauseActiveTransfer() = transferEngine.pause()
    fun resumeActiveTransfer() = transferEngine.resume()
    fun cancelActiveTransfer() = transferEngine.cancel()
    fun clearActiveSession() { _activeSession.value = null }

    fun retryLastTransfer() {
        val (device, files) = lastTransfer ?: return
        _selectedFiles.value = files
        startSendingToDevice(device)
    }

    fun updateDeviceName(name: String) = viewModelScope.launch { settingsRepo.updateDeviceName(name) }
    fun setAutoAccept(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutoAccept(enabled) }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    fun setNotificationsEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setNotificationsEnabled(enabled) }
    fun setDiscoveryEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setDiscoveryEnabled(enabled) }
    fun toggleFavoriteDevice(deviceId: String) = viewModelScope.launch { settingsRepo.toggleFavorite(deviceId) }

    fun setCustomDownloadFolder(treeUri: Uri?, label: String?) = viewModelScope.launch {
        if (treeUri != null) {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        settingsRepo.setCustomDownloadLocation(treeUri?.toString(), label)
    }

    fun refreshTempCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            _tempCacheBytes.value = storageHelper.getTempDirSizeBytes()
        }
    }

    fun deleteTemporaryFiles() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = storageHelper.deleteAllTempFiles()
            _tempCacheBytes.value = storageHelper.getTempDirSizeBytes()
            _statusBannerMessage.value = if (count > 0) "Removed $count temporary file(s)." else "No temporary files to remove."
        }
    }

    fun deleteHistoryEntry(id: String) = viewModelScope.launch(Dispatchers.IO) { historyDao.deleteById(id) }
    fun clearHistory() = viewModelScope.launch(Dispatchers.IO) {
        historyDao.clearAll()
        _statusBannerMessage.value = "Transfer history cleared."
    }

    fun openReceivedFile(entry: TransferHistoryEntry) {
        val uriStr = entry.savedUri ?: return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(uriStr), entry.mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }.onFailure {
            _statusBannerMessage.value = "No installed app can open ${entry.fileName}."
        }
    }

    fun shareReceivedFile(entry: TransferHistoryEntry) {
        val uriStr = entry.savedUri ?: return
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = entry.mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, Uri.parse(uriStr))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share ${entry.fileName}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(chooser)
        }
    }

    fun dismissBannerMessage() { _statusBannerMessage.value = null }

    private fun resolveUriToItem(uri: Uri, hint: FileCategory?): SelectedFileItem? {
        var name = "file_${UUID.randomUUID().toString().take(6)}"
        var size = 0L
        appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        val cleanName = FileSecurityValidator.sanitizeFileName(name)
        val mime = appContext.contentResolver.getType(uri) ?: "application/octet-stream"
        return SelectedFileItem(
            uriString = uri.toString(),
            name = cleanName,
            sizeBytes = size.coerceAtLeast(0L),
            mimeType = mime,
            category = NetworkUtils.inferFileCategory(cleanName, mime, hint)
        )
    }

    override fun onCleared() {
        discoveryEngine.stop()
        transferEngine.stopServer()
        super.onCleared()
    }
}

