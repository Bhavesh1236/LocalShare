package com.myshare.app.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.documentfile.provider.DocumentFile
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.myshare.app.model.ThemeMode
import com.myshare.app.model.TransferDirection
import com.myshare.app.model.TransferHistoryEntry
import com.myshare.app.model.UserSettings
import com.myshare.app.security.FileSecurityValidator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.UUID
import kotlin.math.abs

private val Context.dataStore by preferencesDataStore(name = "myshare_user_settings")

@Entity(tableName = "transfer_history")
data class TransferHistoryEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val direction: String,
    val peerName: String,
    val peerIp: String,
    val status: String,
    val sha256: String,
    val savedUri: String?,
    val timestampMs: Long,
    val tlsEncrypted: Boolean
) {
    fun toModel(): TransferHistoryEntry = TransferHistoryEntry(
        id = id,
        sessionId = sessionId,
        fileName = fileName,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        direction = if (direction == "SENDING") TransferDirection.SENDING else TransferDirection.RECEIVING,
        peerName = peerName,
        peerIp = peerIp,
        status = status,
        sha256 = sha256,
        savedUri = savedUri,
        timestampMs = timestampMs,
        tlsEncrypted = tlsEncrypted
    )

    companion object {
        fun fromModel(entry: TransferHistoryEntry) = TransferHistoryEntity(
            id = entry.id,
            sessionId = entry.sessionId,
            fileName = entry.fileName,
            mimeType = entry.mimeType,
            sizeBytes = entry.sizeBytes,
            direction = entry.direction.name,
            peerName = entry.peerName,
            peerIp = entry.peerIp,
            status = entry.status,
            sha256 = entry.sha256,
            savedUri = entry.savedUri,
            timestampMs = entry.timestampMs,
            tlsEncrypted = entry.tlsEncrypted
        )
    }
}

@Dao
interface TransferHistoryDao {
    @Query("SELECT * FROM transfer_history ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<TransferHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: TransferHistoryEntity)

    @Query("DELETE FROM transfer_history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM transfer_history")
    suspend fun clearAll()
}

@Database(entities = [TransferHistoryEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transferHistoryDao(): TransferHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "myshare_history.db"
                ).build().also { INSTANCE = it }
            }
    }
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val DEVICE_NAME = stringPreferencesKey("device_name")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val SHORT_CODE = stringPreferencesKey("short_code")
        val AUTO_ACCEPT = booleanPreferencesKey("auto_accept")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val DISCOVERY = booleanPreferencesKey("discovery_enabled")
        val DOWNLOAD_TREE_URI = stringPreferencesKey("custom_download_tree_uri")
        val DOWNLOAD_LABEL = stringPreferencesKey("custom_download_label")
        val SERVER_PORT = intPreferencesKey("server_port")
        val FAVORITES = stringSetPreferencesKey("favorite_device_ids")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val deviceId = prefs[Keys.DEVICE_ID] ?: UUID.randomUUID().toString()
        val theme = runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: "SYSTEM") }
            .getOrDefault(ThemeMode.SYSTEM)
        UserSettings(
            deviceName = prefs[Keys.DEVICE_NAME] ?: defaultDeviceAlias(),
            deviceId = deviceId,
            shortCode = prefs[Keys.SHORT_CODE] ?: computeShortCode(deviceId),
            autoAccept = prefs[Keys.AUTO_ACCEPT] ?: false,
            themeMode = theme,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS] ?: true,
            tlsEnabled = true,
            requireTls = true,
            discoveryEnabled = prefs[Keys.DISCOVERY] ?: true,
            customDownloadTreeUri = prefs[Keys.DOWNLOAD_TREE_URI],
            customDownloadLabel = prefs[Keys.DOWNLOAD_LABEL] ?: "Downloads/MyShare",
            serverPort = prefs[Keys.SERVER_PORT] ?: 53317,
            favoriteDeviceIds = prefs[Keys.FAVORITES] ?: emptySet()
        )
    }

    suspend fun ensureInitialized(): UserSettings {
        val current = context.dataStore.data.first()
        if (current[Keys.DEVICE_ID] == null) {
            val id = UUID.randomUUID().toString()
            context.dataStore.edit { prefs ->
                prefs[Keys.DEVICE_ID] = id
                prefs[Keys.DEVICE_NAME] = defaultDeviceAlias()
                prefs[Keys.SHORT_CODE] = computeShortCode(id)
                prefs[Keys.THEME_MODE] = ThemeMode.SYSTEM.name
                prefs[Keys.NOTIFICATIONS] = true
                prefs[Keys.DISCOVERY] = true
                prefs[Keys.AUTO_ACCEPT] = false
                prefs[Keys.DOWNLOAD_LABEL] = "Downloads/MyShare"
                prefs[Keys.SERVER_PORT] = 53317
            }
        }
        return settingsFlow.first()
    }

    suspend fun updateDeviceName(name: String) {
        val cleaned = name.trim().take(32).ifBlank { return }
        context.dataStore.edit { it[Keys.DEVICE_NAME] = cleaned }
    }

    suspend fun setAutoAccept(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_ACCEPT] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATIONS] = enabled }
    }

    suspend fun setDiscoveryEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DISCOVERY] = enabled }
    }

    suspend fun setCustomDownloadLocation(treeUri: String?, label: String?) {
        context.dataStore.edit { prefs ->
            if (treeUri.isNullOrBlank()) {
                prefs.remove(Keys.DOWNLOAD_TREE_URI)
                prefs[Keys.DOWNLOAD_LABEL] = "Downloads/MyShare"
            } else {
                prefs[Keys.DOWNLOAD_TREE_URI] = treeUri
                prefs[Keys.DOWNLOAD_LABEL] = label?.take(64).orEmpty().ifBlank { "Custom Folder" }
            }
        }
    }

    suspend fun toggleFavorite(deviceId: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITES].orEmpty().toMutableSet()
            if (!current.add(deviceId)) current.remove(deviceId)
            prefs[Keys.FAVORITES] = current
        }
    }

    private fun defaultDeviceAlias(): String {
        val model = Build.MODEL?.trim().orEmpty()
        if (model.isNotEmpty()) return model.take(32)
        val adjectives = listOf("Swift", "Bright", "Calm", "Nimble", "Clear", "Noble", "Brave", "Vivid")
        val nouns = listOf("Falcon", "Dolphin", "Lynx", "Orion", "Comet", "Cedar", "River", "Beacon")
        val h = abs(Build.FINGERPRINT.hashCode())
        return "${adjectives[h % adjectives.size]} ${nouns[(h / adjectives.size) % nouns.size]}"
    }

    private fun computeShortCode(deviceId: String): String =
        ((abs(deviceId.hashCode()) % 900) + 100).toString()
}

class FileStorageHelper(private val context: Context) {
    private val tempDir: File
        get() = File(context.cacheDir, "myshare_temp").apply { mkdirs() }

    fun createTempPartFile(fileId: String): File =
        File(tempDir, "${FileSecurityValidator.sanitizeFileName(fileId)}.part")

    fun getTempDirSizeBytes(): Long =
        tempDir.listFiles()?.sumOf { it.length() } ?: 0L

    fun deleteAllTempFiles(): Int {
        var deleted = 0
        tempDir.listFiles()?.forEach { if (it.delete()) deleted++ }
        return deleted
    }

    fun saveReceivedFile(
        tempFile: File,
        fileName: String,
        mimeType: String,
        customTreeUri: String?
    ): Uri {
        val cleanName = FileSecurityValidator.sanitizeFileName(fileName)
        if (!customTreeUri.isNullOrBlank()) {
            val tree = DocumentFile.fromTreeUri(context, Uri.parse(customTreeUri))
            val doc = tree?.createFile(mimeType.ifBlank { "application/octet-stream" }, cleanName)
            if (doc != null) {
                context.contentResolver.openOutputStream(doc.uri)?.use { out ->
                    tempFile.inputStream().use { input -> input.copyTo(out) }
                }
                return doc.uri
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, cleanName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/MyShare")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    tempFile.inputStream().use { input -> input.copyTo(out) }
                }
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                context.contentResolver.update(uri, done, null, null)
                return uri
            }
        }

        val fallbackDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "MyShare").apply {
            mkdirs()
        }
        val dest = File(fallbackDir, cleanName)
        tempFile.copyTo(dest, overwrite = true)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
    }
}

