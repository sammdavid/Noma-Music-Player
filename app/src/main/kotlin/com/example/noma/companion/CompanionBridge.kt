package com.example.noma.companion

import com.example.noma.data.Song
import com.example.noma.player.UserPlaylist
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.InputStream
import java.util.concurrent.atomic.AtomicReference

data class CompanionClient(
    val id: String,
    val name: String,
    val remoteAddress: String,
    val pairedAtMs: Long,
    val lastSeenMs: Long
)

data class CompanionServerState(
    val isRunning: Boolean = false,
    val isStarting: Boolean = false,
    val port: Int = DEFAULT_PORT,
    val localIpAddress: String? = null,
    val pairingPin: String = "",
    val connectedClients: List<CompanionClient> = emptyList(),
    val isRoutingToPc: Boolean = false,
    val tracksUploaded: Int = 0,
    val errorMessage: String? = null
) {
    val serverUrl: String?
        get() = localIpAddress?.let { "http://$it:$port" }

    companion object {
        const val DEFAULT_PORT = 8765
        const val PROTOCOL_VERSION = 1
    }
}

data class RemoteDesktopCommand(
    val seq: Long,
    val action: String,
    val songIds: List<Long> = emptyList(),
    val startIndex: Int = 0,
    val positionMs: Long = 0L,
    val shuffle: Boolean? = null,
    val repeatMode: String? = null
)

data class RemotePlaybackReport(
    val active: Boolean,
    val currentSongId: Long?,
    val isPlaying: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val shuffle: Boolean,
    val repeatMode: String
)

/**
 * Thread-safe zero-CPU long-poll bus for phone -> PC Spotify Connect–style handoff
 * and remote control, plus PC -> phone live playback state sync.
 */
class RemoteCommandBus {
    private val lock = Object()
    private var seqCounter: Long = 0L
    private var latestCommand: RemoteDesktopCommand? = null

    @Volatile
    var isRoutingToPc: Boolean = false

    @Volatile
    var onDesktopStateReported: ((RemotePlaybackReport) -> Unit)? = null

    fun enqueue(
        action: String,
        songIds: List<Long> = emptyList(),
        startIndex: Int = 0,
        positionMs: Long = 0L,
        shuffle: Boolean? = null,
        repeatMode: String? = null
    ): RemoteDesktopCommand {
        synchronized(lock) {
            seqCounter += 1L
            val cmd = RemoteDesktopCommand(
                seq = seqCounter,
                action = action,
                songIds = songIds,
                startIndex = startIndex,
                positionMs = positionMs,
                shuffle = shuffle,
                repeatMode = repeatMode
            )
            latestCommand = cmd
            lock.notifyAll()
            return cmd
        }
    }

    fun initialPoll(): Pair<Long, RemoteDesktopCommand?> {
        synchronized(lock) {
            val pendingHandoff = latestCommand?.takeIf {
                isRoutingToPc && it.action == "handoff_queue"
            }
            return seqCounter to pendingHandoff
        }
    }

    fun awaitAfter(afterSeq: Long, timeoutMs: Long): Pair<Long, RemoteDesktopCommand?> {
        val deadline = System.currentTimeMillis() + timeoutMs.coerceAtLeast(0L)
        synchronized(lock) {
            while (seqCounter <= afterSeq) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0L) break
                try {
                    lock.wait(remaining)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
            val cmd = latestCommand?.takeIf { it.seq > afterSeq }
            return seqCounter to cmd
        }
    }

    fun wakeAll() {
        synchronized(lock) {
            lock.notifyAll()
        }
    }

    fun reportState(report: RemotePlaybackReport) {
        onDesktopStateReported?.invoke(report)
    }
}

data class CompanionSongEntry(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val codec: String?,
    val bitrateKbps: Int?,
    val genre: String?,
    val displayName: String?,
    val year: Int?,
    val sizeBytes: Long?,
    val trackNumber: Int?,
    val albumArtist: String?,
    val hasArt: Boolean
)

data class CompanionPlaylistEntry(
    val id: String,
    val name: String,
    val songIds: List<Long>,
    val hasCustomCover: Boolean
)

data class CompanionLibrarySnapshot(
    val songs: List<CompanionSongEntry> = emptyList(),
    val playlists: List<CompanionPlaylistEntry> = emptyList(),
    val favoriteSongIds: List<Long> = emptyList(),
    val folderFilterCount: Int = 0
)

data class OpenedAudioStream(
    val inputStream: InputStream,
    val totalLength: Long,
    val mimeType: String,
    val fileName: String
)

data class OpenedArtData(
    val bytes: ByteArray,
    val mimeType: String
)

data class UploadResult(
    val success: Boolean,
    val savedPath: String? = null,
    val error: String? = null
)

/**
 * Platform-independent data provider interface so [CompanionHttpServer] can be tested
 * directly on JVM without Android runtime dependencies.
 */
interface CompanionDataSource {
    val deviceName: String
    val nomaVersion: String

    fun getLibrarySnapshot(): CompanionLibrarySnapshot
    fun openAudioStream(songId: Long): OpenedAudioStream?
    fun loadSongArt(songId: Long): OpenedArtData?
    fun loadPlaylistArt(playlistId: String): OpenedArtData?
    fun saveUploadedTrack(
        fileName: String,
        relativeSubDir: String,
        mimeType: String,
        contentLength: Long,
        bodyStream: InputStream
    ): UploadResult
}

/**
 * App-wide singleton bridge connecting [com.example.noma.player.PlayerViewModel],
 * [com.example.noma.service.CompanionServerService], and Compose UI surfaces.
 */
object CompanionBridge {
    private val _state = MutableStateFlow(CompanionServerState())
    val state: StateFlow<CompanionServerState> = _state.asStateFlow()

    val remoteBus = RemoteCommandBus()

    private val rawSongsRef = AtomicReference<List<Song>>(emptyList())
    private val rawPlaylistsRef = AtomicReference<List<UserPlaylist>>(emptyList())
    private val snapshotRef = AtomicReference(CompanionLibrarySnapshot())

    @Volatile
    var onLibraryMutated: (() -> Unit)? = null

    @Volatile
    var onRequestRouteToPc: ((Boolean) -> Unit)? = null

    fun requestRouteToPc(enable: Boolean) {
        onRequestRouteToPc?.invoke(enable)
    }

    fun setRoutingToPc(routing: Boolean) {
        remoteBus.isRoutingToPc = routing
        updateState { it.copy(isRoutingToPc = routing) }
    }

    fun updateLibrary(
        songs: List<Song>,
        playlists: List<UserPlaylist>,
        favoriteSongIds: List<Long>,
        folderFilterCount: Int
    ) {
        rawSongsRef.set(songs)
        rawPlaylistsRef.set(playlists)
        snapshotRef.set(
            CompanionLibrarySnapshot(
                songs = songs.map { s ->
                    CompanionSongEntry(
                        id = s.id,
                        title = s.title,
                        artist = s.artist,
                        album = s.album,
                        durationMs = s.duration,
                        codec = s.codec,
                        bitrateKbps = s.bitrate,
                        genre = s.genre,
                        displayName = s.displayName,
                        year = s.year,
                        sizeBytes = s.sizeBytes,
                        trackNumber = s.trackNumber,
                        albumArtist = s.albumArtist,
                        hasArt = s.albumArtUri != null
                    )
                },
                playlists = playlists.map { pl ->
                    CompanionPlaylistEntry(
                        id = pl.id,
                        name = pl.name,
                        songIds = pl.songIds,
                        hasCustomCover = !pl.coverUri.isNullOrBlank()
                    )
                },
                favoriteSongIds = favoriteSongIds,
                folderFilterCount = folderFilterCount
            )
        )
    }

    fun currentLibrarySnapshot(): CompanionLibrarySnapshot = snapshotRef.get()

    fun findRawSong(songId: Long): Song? = rawSongsRef.get().firstOrNull { it.id == songId }

    fun findRawPlaylist(playlistId: String): UserPlaylist? = rawPlaylistsRef.get().firstOrNull { it.id == playlistId }

    fun updateState(transform: (CompanionServerState) -> CompanionServerState) {
        _state.value = transform(_state.value)
    }

    fun notifyLibraryUploaded() {
        updateState { it.copy(tracksUploaded = it.tracksUploaded + 1) }
        onLibraryMutated?.invoke()
    }
}
