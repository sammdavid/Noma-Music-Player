package com.example.noma.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.PowerManager
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.noma.MainActivity
import com.example.noma.R
import com.example.noma.companion.CompanionBridge
import com.example.noma.companion.CompanionDataSource
import com.example.noma.companion.CompanionHttpServer
import com.example.noma.companion.CompanionLibrarySnapshot
import com.example.noma.companion.CompanionServerState
import com.example.noma.companion.OpenedArtData
import com.example.noma.companion.OpenedAudioStream
import com.example.noma.companion.UploadResult
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * Foreground Service hosting [CompanionHttpServer] on local Wi-Fi / USB (`adb forward`),
 * holding low-latency Wi-Fi + partial wake locks while active and broadcasting `_noma._tcp.` via NSD.
 */
class CompanionServerService : Service() {

    private var httpServer: CompanionHttpServer? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var nsdManager: NsdManager? = null
    private var nsdRegistrationListener: NsdManager.RegistrationListener? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_ROTATE_PIN -> {
                val newPin = httpServer?.rotatePin()
                if (newPin != null) {
                    CompanionBridge.updateState { it.copy(pairingPin = newPin) }
                    refreshNotification()
                }
                return START_STICKY
            }
            ACTION_REVOKE_CLIENTS -> {
                val newPin = httpServer?.revokeAllClients()
                if (newPin != null) {
                    if (CompanionBridge.state.value.isRoutingToPc) {
                        CompanionBridge.requestRouteToPc(false)
                    }
                    CompanionBridge.updateState {
                        it.copy(pairingPin = newPin, connectedClients = emptyList(), isRoutingToPc = false)
                    }
                    refreshNotification()
                }
                return START_STICKY
            }
            else -> {
                startCompanionServer()
                return START_STICKY
            }
        }
    }

    private fun startCompanionServer() {
        if (httpServer != null) {
            val ip = detectLocalIpv4Address()
            CompanionBridge.updateState { it.copy(localIpAddress = ip) }
            refreshNotification()
            return
        }

        CompanionBridge.updateState { it.copy(isStarting = true, errorMessage = null) }
        ensureNotificationChannel()

        // Enter foreground immediately so Android 12–16 never times out startForegroundService()
        val initialNotification = buildNotification(
            address = "Starting server...",
            pin = "",
            clientCount = 0
        )
        startForegroundCompat(initialNotification)

        try {
            acquireLocks()

            val dataSource = AndroidCompanionDataSource(applicationContext)
            val server = CompanionHttpServer(
                dataSource = dataSource,
                preferredPort = CompanionServerState.DEFAULT_PORT,
                onClientsChanged = { clients ->
                    CompanionBridge.updateState { it.copy(connectedClients = clients) }
                    refreshNotification()
                }
            )
            val boundPort = server.start()
            httpServer = server

            val localIp = detectLocalIpv4Address()
            CompanionBridge.updateState {
                it.copy(
                    isRunning = true,
                    isStarting = false,
                    port = boundPort,
                    localIpAddress = localIp,
                    pairingPin = server.currentPin,
                    connectedClients = emptyList(),
                    errorMessage = null
                )
            }

            registerNsdService(boundPort)
            refreshNotification()
        } catch (e: Exception) {
            CompanionBridge.updateState {
                it.copy(
                    isRunning = false,
                    isStarting = false,
                    errorMessage = e.message ?: "Failed to start PC Connect server"
                )
            }
            stopSelf()
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)
    }

    private fun acquireLocks() {
        runCatching {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wm != null) {
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(mode, "noma:companion_wifi").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }
        runCatching {
            val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "noma:companion_wake").apply {
                    setReferenceCounted(false)
                    acquire(4L * 60L * 60L * 1000L) // 4h safety cap
                }
            }
        }
    }

    private fun releaseLocks() {
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        wifiLock = null
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun registerNsdService(port: Int) {
        runCatching {
            val manager = applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
            nsdManager = manager
            val info = NsdServiceInfo().apply {
                serviceName = "Noma-${Build.MODEL}".take(48)
                serviceType = NSD_SERVICE_TYPE
                setPort(port)
                setAttribute("device", Build.MODEL ?: "Android")
                setAttribute("version", CompanionServerState.PROTOCOL_VERSION.toString())
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(serviceInfo: NsdServiceInfo) = Unit
                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
            }
            nsdRegistrationListener = listener
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    private fun unregisterNsdService() {
        val listener = nsdRegistrationListener ?: return
        nsdRegistrationListener = null
        runCatching {
            nsdManager?.unregisterService(listener)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "PC Connect Server",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active while NOMA is sharing your local library with Noma Desktop"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun refreshNotification() {
        val st = CompanionBridge.state.value
        val address = st.serverUrl ?: "Port ${st.port} (USB / LAN)"
        val notification = buildNotification(
            address = address,
            pin = st.pairingPin,
            clientCount = st.connectedClients.size
        )
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification)
    }

    private fun buildNotification(address: String, pin: String, clientCount: Int): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, CompanionServerService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = buildString {
            append(address)
            if (pin.isNotEmpty()) append(" · PIN $pin")
            if (clientCount > 0) {
                append(" · $clientCount PC connected")
            }
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("NOMA PC Connect Active")
            .setContentText(contentText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    override fun onDestroy() {
        if (CompanionBridge.state.value.isRoutingToPc) {
            CompanionBridge.requestRouteToPc(false)
        }
        unregisterNsdService()
        httpServer?.stop()
        httpServer = null
        releaseLocks()
        CompanionBridge.updateState {
            it.copy(
                isRunning = false,
                isStarting = false,
                pairingPin = "",
                connectedClients = emptyList(),
                isRoutingToPc = false
            )
        }
        super.onDestroy()
    }

    private fun detectLocalIpv4Address(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            var fallback: String? = null
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val addrs = iface.inetAddresses.toList()
                for (addr in addrs) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        val host = addr.hostAddress ?: continue
                        if (iface.name.startsWith("wlan", ignoreCase = true)) {
                            return host
                        }
                        if (fallback == null) fallback = host
                    }
                }
            }
            fallback
        }.getOrNull()
    }

    private class AndroidCompanionDataSource(
        private val appContext: Context
    ) : CompanionDataSource {

        override val deviceName: String =
            listOfNotNull(
                Build.MANUFACTURER?.takeIf { it.isNotBlank() },
                Build.MODEL?.takeIf { it.isNotBlank() }
            ).distinct().joinToString(" ").ifBlank { "Android Device" }

        override val nomaVersion: String by lazy {
            runCatching {
                @Suppress("DEPRECATION")
                appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName
            }.getOrNull().orEmpty().ifBlank { "1.0" }
        }

        override fun getLibrarySnapshot(): CompanionLibrarySnapshot =
            CompanionBridge.currentLibrarySnapshot()

        override fun openAudioStream(songId: Long): OpenedAudioStream? {
            val song = CompanionBridge.findRawSong(songId) ?: return null
            val cr = appContext.contentResolver
            val afd = runCatching { cr.openAssetFileDescriptor(song.uri, "r") }.getOrNull()
            if (afd != null) {
                val length = when {
                    afd.declaredLength > 0L -> afd.declaredLength
                    afd.length > 0L -> afd.length
                    (song.sizeBytes ?: 0L) > 0L -> song.sizeBytes!!
                    else -> {
                        runCatching { afd.close() }
                        return null
                    }
                }
                val stream = runCatching { afd.createInputStream() }.getOrNull()
                if (stream != null) {
                    val fileName = song.displayName?.takeIf { it.isNotBlank() }
                        ?: "${song.artist} - ${song.title}.${song.codec?.lowercase() ?: "audio"}"
                    val mime = cr.getType(song.uri)
                        ?: CompanionHttpServer.guessMimeType(song.displayName ?: song.codec)
                    return OpenedAudioStream(
                        inputStream = stream,
                        totalLength = length,
                        mimeType = mime,
                        fileName = fileName
                    )
                } else {
                    runCatching { afd.close() }
                }
            }

            val size = song.sizeBytes ?: return null
            val stream = runCatching { cr.openInputStream(song.uri) }.getOrNull() ?: return null
            val fileName = song.displayName?.takeIf { it.isNotBlank() }
                ?: "${song.artist} - ${song.title}.${song.codec?.lowercase() ?: "audio"}"
            val mime = cr.getType(song.uri)
                ?: CompanionHttpServer.guessMimeType(song.displayName ?: song.codec)
            return OpenedAudioStream(
                inputStream = stream,
                totalLength = size,
                mimeType = mime,
                fileName = fileName
            )
        }

        override fun loadSongArt(songId: Long): OpenedArtData? {
            val song = CompanionBridge.findRawSong(songId) ?: return null
            // 1. Try MediaStore albumArtUri first
            song.albumArtUri?.let { artUri ->
                val bytes = runCatching {
                    appContext.contentResolver.openInputStream(artUri)?.use { it.readBytes() }
                }.getOrNull()
                if (bytes != null && bytes.isNotEmpty()) {
                    return OpenedArtData(bytes, detectImageMime(bytes))
                }
            }
            // 2. Fallback to embedded cover art directly from the audio file
            val retriever = MediaMetadataRetriever()
            return try {
                retriever.setDataSource(appContext, song.uri)
                val embedded = retriever.embeddedPicture
                if (embedded != null && embedded.isNotEmpty()) {
                    OpenedArtData(embedded, detectImageMime(embedded))
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }

        override fun loadPlaylistArt(playlistId: String): OpenedArtData? {
            val playlist = CompanionBridge.findRawPlaylist(playlistId) ?: return null
            playlist.coverUri?.let { raw ->
                val bytes = runCatching {
                    appContext.contentResolver.openInputStream(Uri.parse(raw))?.use { it.readBytes() }
                }.getOrNull()
                if (bytes != null && bytes.isNotEmpty()) {
                    return OpenedArtData(bytes, detectImageMime(bytes))
                }
            }
            val firstSongId = playlist.songIds.firstOrNull() ?: return null
            return loadSongArt(firstSongId)
        }

        override fun saveUploadedTrack(
            fileName: String,
            relativeSubDir: String,
            mimeType: String,
            contentLength: Long,
            bodyStream: InputStream
        ): UploadResult {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveUploadViaMediaStore(fileName, relativeSubDir, mimeType, bodyStream)
            } else {
                saveUploadLegacy(fileName, relativeSubDir, mimeType, bodyStream)
            }
        }

        private fun saveUploadViaMediaStore(
            fileName: String,
            relativeSubDir: String,
            mimeType: String,
            bodyStream: InputStream
        ): UploadResult {
            val cr = appContext.contentResolver
            val relPathWithSlash = if (relativeSubDir.endsWith("/")) relativeSubDir else "$relativeSubDir/"
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.RELATIVE_PATH, relPathWithSlash)
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val insertedUri = runCatching {
                cr.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            }.getOrNull() ?: return UploadResult(false, error = "MediaStore insert failed")

            return try {
                cr.openOutputStream(insertedUri, "w")?.use { out ->
                    val buf = ByteArray(CompanionHttpServer.STREAM_CHUNK_BYTES)
                    while (true) {
                        val read = bodyStream.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                    out.flush()
                } ?: throw IllegalStateException("Could not open MediaStore output stream")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }
                cr.update(insertedUri, doneValues, null, null)
                CompanionBridge.notifyLibraryUploaded()
                UploadResult(true, savedPath = "$relPathWithSlash$fileName")
            } catch (e: Exception) {
                runCatching { cr.delete(insertedUri, null, null) }
                UploadResult(false, error = e.message ?: "Write failed")
            }
        }

        private fun saveUploadLegacy(
            fileName: String,
            relativeSubDir: String,
            mimeType: String,
            bodyStream: InputStream
        ): UploadResult {
            return try {
                @Suppress("DEPRECATION")
                val musicRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                val sub = relativeSubDir.removePrefix("Music").trimStart('/')
                val targetDir = if (sub.isEmpty()) musicRoot else File(musicRoot, sub)
                if (!targetDir.exists()) targetDir.mkdirs()

                val targetFile = File(targetDir, fileName)
                FileOutputStream(targetFile).use { out ->
                    val buf = ByteArray(CompanionHttpServer.STREAM_CHUNK_BYTES)
                    while (true) {
                        val read = bodyStream.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                    out.flush()
                }
                MediaScannerConnection.scanFile(
                    appContext,
                    arrayOf(targetFile.absolutePath),
                    arrayOf(mimeType)
                ) { _, _ ->
                    CompanionBridge.notifyLibraryUploaded()
                }
                UploadResult(true, savedPath = targetFile.absolutePath)
            } catch (e: Exception) {
                UploadResult(false, error = e.message ?: "Legacy write failed")
            }
        }

        private fun detectImageMime(bytes: ByteArray): String =
            if (bytes.size >= 4 &&
                bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte()
            ) {
                "image/png"
            } else {
                "image/jpeg"
            }
    }

    companion object {
        const val ACTION_START = "com.example.noma.action.COMPANION_START"
        const val ACTION_STOP = "com.example.noma.action.COMPANION_STOP"
        const val ACTION_ROTATE_PIN = "com.example.noma.action.COMPANION_ROTATE_PIN"
        const val ACTION_REVOKE_CLIENTS = "com.example.noma.action.COMPANION_REVOKE_CLIENTS"

        private const val CHANNEL_ID = "noma_pc_connect_channel"
        private const val NOTIFICATION_ID = 2002
        private const val NSD_SERVICE_TYPE = "_noma._tcp."

        fun start(context: Context) {
            val intent = Intent(context, CompanionServerService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CompanionServerService::class.java))
        }

        fun rotatePin(context: Context) {
            val intent = Intent(context, CompanionServerService::class.java).apply {
                action = ACTION_ROTATE_PIN
            }
            context.startService(intent)
        }

        fun revokeClients(context: Context) {
            val intent = Intent(context, CompanionServerService::class.java).apply {
                action = ACTION_REVOKE_CLIENTS
            }
            context.startService(intent)
        }
    }
}
