package com.example.noma.ui.collection

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.ShuffleOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.noma.data.ArtistAbout
import com.example.noma.data.ArtistBioRepository
import com.example.noma.data.ArtistImageRepository
import com.example.noma.data.DeezerArtistProfile
import com.example.noma.data.DeezerDiscoveryRepository
import com.example.noma.data.EmbeddedMetadataCache
import com.example.noma.NomaScreen
import com.example.noma.data.MediaSource
import com.example.noma.ui.acquire.toAcquireScreen
import com.example.noma.data.RecommendedTrack
import com.example.noma.data.Song
import com.example.noma.data.displayTitle
import com.example.noma.data.extractFeaturedArtists
import com.example.noma.data.extractReleaseYear
import com.example.noma.data.formattedDuration
import com.example.noma.data.isAlbumCreatedByArtist
import com.example.noma.data.primaryArtistNames
import com.example.noma.data.songCreditsArtist
import com.example.noma.data.sortedByAlbumTrackOrder
import com.example.noma.data.splitArtistNames
import com.example.noma.player.PlayerViewModel
import com.example.noma.player.RecentlyPlayedType
import com.example.noma.ui.components.AnimatedEqualizerBars
import com.example.noma.ui.components.CollectionAmbientBackdrop
import com.example.noma.ui.components.CollectionAmbientCardBorder
import com.example.noma.ui.components.CollectionAmbientCardFill
import com.example.noma.ui.components.CollectionAmbientDivider
import com.example.noma.ui.components.CollectionAmbientOnSurface
import com.example.noma.ui.components.CollectionAmbientOnSurfaceVariant
import com.example.noma.ui.components.CollectionAmbientSolidButton
import com.example.noma.ui.components.CollectionMiniPlayer
import com.example.noma.ui.components.CollectionTopBar
import com.example.noma.ui.components.OnlinePreviewTrackRow
import com.example.noma.ui.components.TrackArtwork
import com.example.noma.ui.components.nomaLightShadow
import com.example.noma.ui.components.rememberCollectionCollapseFraction
import com.example.noma.ui.components.rememberHomeCardStyle
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaOnPrimary
import com.example.noma.ui.theme.NomaSurfaceContainer
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.PlusJakartaSansFamily
import com.example.noma.ui.theme.currentNomaThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private val NomaOnSurface: Color get() = CollectionAmbientOnSurface
private val NomaOnSurfaceVariant: Color get() = CollectionAmbientOnSurfaceVariant
private val NomaCardSurface: Color get() = CollectionAmbientCardFill
private val NomaOutlineVariant: Color get() = Color.White.copy(alpha = 0.28f)

private val ArtistHorizontalMargin = 20.dp
private val ArtistPillBackground: Color get() = CollectionAmbientCardFill
private val ArtistPillBorder: Color get() = CollectionAmbientCardBorder

private data class ArtistRelease(
    val title: String,
    val artistCredit: String,
    val songs: List<Song>,
    val artworkUri: Uri?,
    val releaseKind: String,
    val year: Int?,
    val totalDurationMs: Long,
    val totalSizeBytes: Long,
    val codec: String,
    val avgBitrateKbps: Int?,
    val genre: String?,
    val featuredArtists: List<String>,
    val source: MediaSource = MediaSource.LOCAL,
    val remoteArtworkUrl: String? = null,
    val deezerAlbumId: Long? = null,
    val releaseDateText: String? = null,
    val trackCountOverride: Int? = null
)

private data class FeaturedAppearance(
    val song: Song,
    val albumName: String,
    val albumCreator: String,
    val year: Int?
)

@Composable
fun ArtistScreen(
    artistName: String,
    onBack: () -> Unit,
    onOpenAlbum: (String, Long?) -> Unit,
    onOpenNowPlaying: () -> Unit,
    playerViewModel: PlayerViewModel? = null,
    source: MediaSource = MediaSource.LOCAL,
    deezerArtistId: Long? = null,
    onAcquire: (NomaScreen.Acquire) -> Unit = {}
) {
    val context = LocalContext.current
    val isOnline = source == MediaSource.DEEZER && deezerArtistId != null

    val allSongs by playerViewModel?.songs?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyList()) }
    val currentSong by playerViewModel?.currentSong?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) }
    val isPlaying by playerViewModel?.isPlaying?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val isMiniPlayerDismissed by playerViewModel?.isMiniPlayerDismissed?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val isShuffleEnabled by playerViewModel?.isShuffleEnabled?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val audioOutput by playerViewModel?.audioOutput?.collectAsStateWithLifecycle() ?: remember { mutableStateOf("Phone Speaker") }
    val previewTrackId by playerViewModel?.previewTrackId?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) }
    val previewProgress by playerViewModel?.previewProgress?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(0f) }
    val isPreviewBuffering by playerViewModel?.isPreviewBuffering?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }

    // ── Online Deezer Artist Profile (in-memory cached by artist.id) ─────────
    var deezerProfile by remember(deezerArtistId) {
        mutableStateOf<DeezerArtistProfile?>(
            if (isOnline && deezerArtistId != null) DeezerDiscoveryRepository.getCachedArtistProfile(deezerArtistId) else null
        )
    }
    var isLoadingOnline by remember(deezerArtistId) {
        mutableStateOf(isOnline && deezerProfile == null)
    }
    LaunchedEffect(isOnline, deezerArtistId) {
        val artistId = deezerArtistId
        if (!isOnline || artistId == null) return@LaunchedEffect
        val cached = DeezerDiscoveryRepository.getCachedArtistProfile(artistId)
        if (cached != null) {
            deezerProfile = cached
            isLoadingOnline = false
        } else {
            isLoadingOnline = true
            deezerProfile = DeezerDiscoveryRepository.getArtistProfile(artistId)
            isLoadingOnline = false
        }
    }
    DisposableEffect(isOnline) {
        onDispose {
            if (isOnline) {
                playerViewModel?.stopPreview()
            }
        }
    }

    // Separate artist's own discography (creator) from tracks where they are only featured (Local only)
    val (localOwnReleases, featuredAppearances) = remember(allSongs, artistName, isOnline) {
        if (isOnline) return@remember emptyList<ArtistRelease>() to emptyList<FeaturedAppearance>()
        val albumsByName = allSongs.groupBy { it.album.ifBlank { it.title } }
        val releases = mutableListOf<ArtistRelease>()
        val features = mutableListOf<FeaturedAppearance>()

        albumsByName.forEach { (albumName, albumSongs) ->
            val artistAppearsInAlbum = albumSongs.any { song ->
                songCreditsArtist(song, artistName) ||
                    (song.albumArtist?.let { aa ->
                        splitArtistNames(aa).any { it.equals(artistName, ignoreCase = true) }
                    } == true)
            }
            if (!artistAppearsInAlbum) return@forEach

            val sortedAlbumSongs = albumSongs.sortedByAlbumTrackOrder()

            if (isAlbumCreatedByArtist(sortedAlbumSongs, artistName)) {
                val trackCount = sortedAlbumSongs.size
                val releaseKind = when {
                    trackCount <= 1 -> "Single"
                    trackCount in 2..6 -> "EP"
                    else -> "Album"
                }
                val albumArtistLabel = sortedAlbumSongs
                    .firstNotNullOfOrNull { it.albumArtist?.trim()?.takeIf { a -> a.isNotEmpty() && !a.equals("Various Artists", ignoreCase = true) } }
                    ?: artistName
                val year = sortedAlbumSongs.firstNotNullOfOrNull { it.year }
                val totalDuration = sortedAlbumSongs.sumOf { it.duration }
                val totalSize = sortedAlbumSongs.sumOf { it.sizeBytes ?: 0L }
                val dominantCodec = sortedAlbumSongs
                    .mapNotNull { it.codec }
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key ?: "AUDIO"
                val bitrates = sortedAlbumSongs.mapNotNull { it.bitrate }
                val avgBitrate = if (bitrates.isNotEmpty()) bitrates.average().toInt() else null
                val genre = sortedAlbumSongs.firstNotNullOfOrNull { it.genre?.trim()?.takeIf { g -> g.isNotEmpty() } }
                val featured = extractFeaturedArtists(sortedAlbumSongs, artistName)

                releases.add(
                    ArtistRelease(
                        title = albumName,
                        artistCredit = albumArtistLabel,
                        songs = sortedAlbumSongs,
                        artworkUri = sortedAlbumSongs.firstNotNullOfOrNull { it.albumArtUri },
                        releaseKind = releaseKind,
                        year = year,
                        totalDurationMs = totalDuration,
                        totalSizeBytes = totalSize,
                        codec = dominantCodec,
                        avgBitrateKbps = avgBitrate,
                        genre = genre,
                        featuredArtists = featured
                    )
                )
            } else {
                // Artist is only featured on someone else's album/release
                val albumCreator = sortedAlbumSongs
                    .firstNotNullOfOrNull { it.albumArtist?.trim()?.takeIf { a -> a.isNotEmpty() } }
                    ?: sortedAlbumSongs
                        .firstOrNull { song -> !primaryArtistNames(song.artist).any { it.equals(artistName, ignoreCase = true) } }
                        ?.let { primaryArtistNames(it.artist).joinToString(", ") }
                    ?: sortedAlbumSongs.first().artist

                sortedAlbumSongs
                    .filter { songCreditsArtist(it, artistName) }
                    .forEach { song ->
                        features.add(
                            FeaturedAppearance(
                                song = song,
                                albumName = albumName,
                                albumCreator = albumCreator,
                                year = song.year ?: sortedAlbumSongs.firstNotNullOfOrNull { it.year }
                            )
                        )
                    }
            }
        }

        val sortedReleases = releases.sortedWith(
            compareByDescending<ArtistRelease> { it.year ?: 0 }
                .thenByDescending { it.songs.size }
                .thenBy { it.title.lowercase() }
        )
        val sortedFeatures = features.sortedWith(
            compareByDescending<FeaturedAppearance> { it.year ?: 0 }
                .thenBy { it.song.title.lowercase() }
        )
        sortedReleases to sortedFeatures
    }

    val ownReleases = remember(isOnline, localOwnReleases, deezerProfile) {
        if (!isOnline) {
            localOwnReleases
        } else {
            val profile = deezerProfile ?: return@remember emptyList()
            profile.albums.map { album ->
                ArtistRelease(
                    title = album.title,
                    artistCredit = album.artistName,
                    songs = emptyList(),
                    artworkUri = null,
                    releaseKind = album.recordType,
                    year = extractReleaseYear(album.releaseDate)?.toIntOrNull(),
                    totalDurationMs = 0L,
                    totalSizeBytes = 0L,
                    codec = "",
                    avgBitrateKbps = null,
                    genre = null,
                    featuredArtists = emptyList(),
                    source = MediaSource.DEEZER,
                    remoteArtworkUrl = album.coverBigUrl ?: album.coverUrl,
                    deezerAlbumId = album.id,
                    releaseDateText = album.releaseDate,
                    trackCountOverride = album.trackCount.takeIf { it > 0 }
                )
            }
        }
    }
    val onlineTopTracks: List<RecommendedTrack> = remember(isOnline, deezerProfile) {
        if (isOnline) deezerProfile?.topTracks.orEmpty().take(5) else emptyList()
    }
    val displayArtistName = if (isOnline) (deezerProfile?.name ?: artistName) else artistName

    // All songs associated with this artist (local only)
    val allArtistSongs = remember(ownReleases, featuredAppearances, isOnline) {
        if (isOnline) emptyList()
        else (ownReleases.flatMap { it.songs } + featuredAppearances.map { it.song }).distinctBy { it.id }
    }
    val heroArtworkUri = remember(ownReleases, featuredAppearances, isOnline) {
        if (isOnline) null
        else ownReleases.firstNotNullOfOrNull { it.artworkUri }
            ?: featuredAppearances.firstNotNullOfOrNull { it.song.albumArtUri }
    }
    var localPortraitUrl by remember(artistName, isOnline) {
        mutableStateOf(if (isOnline) null else ArtistImageRepository.getCached(context, artistName))
    }
    LaunchedEffect(artistName, allArtistSongs, isOnline) {
        if (!isOnline && localPortraitUrl == null) {
            localPortraitUrl = ArtistImageRepository.getArtistImageUrl(context, artistName, allArtistSongs)
        }
    }
    val artistPortraitUrl = if (isOnline) deezerProfile?.pictureXlUrl else localPortraitUrl

    var artistAbout by remember(artistName, isOnline) {
        mutableStateOf(if (isOnline) null else ArtistBioRepository.getCached(context, artistName))
    }
    LaunchedEffect(artistName, allArtistSongs, isOnline) {
        if (!isOnline && artistAbout == null && allArtistSongs.isNotEmpty()) {
            artistAbout = ArtistBioRepository.getArtistAbout(context, artistName, allArtistSongs)
        }
    }

    val totalDurationLabel = remember(allArtistSongs) {
        if (allArtistSongs.isEmpty()) "" else formatDurationMinutes(allArtistSongs.sumOf { it.duration })
    }
    val isArtistActive = !isOnline && currentSong != null && allArtistSongs.any { it.id == currentSong?.id }
    val isArtistPlaying = isArtistActive && isPlaying

    // Read embedded release dates via shared bounded LRU cache (local only)
    var releaseDatesByAlbum by remember(artistName, ownReleases.size, isOnline) { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(artistName, ownReleases, isOnline) {
        if (isOnline || ownReleases.isEmpty()) return@LaunchedEffect
        val resolved = buildMap {
            ownReleases.forEach { release ->
                val sample = release.songs.firstOrNull() ?: return@forEach
                val meta = EmbeddedMetadataCache.getOrLoad(context, sample)
                val formatted = meta.releaseDate ?: release.year?.toString()
                if (formatted != null) {
                    put(release.title, formatted)
                }
            }
        }
        releaseDatesByAlbum = resolved
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()
    val topBarCollapse by rememberCollectionCollapseFraction(listState)
    var showAllDiscography by remember(artistName, deezerArtistId) { mutableStateOf(false) }
    var showAllTracks by remember(artistName, deezerArtistId) { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        // Continuous full-screen subtle blurred-artwork ambient backdrop (matching Album, Playlist & NowPlaying)
        CollectionAmbientBackdrop(artworkModel = artistPortraitUrl ?: heroArtworkUri)

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                bottom = navBarBottom + if (currentSong != null) 96.dp else 36.dp
            )
        ) {
            // ── Full-Width Edge-to-Edge Dissolving Artist Hero Portrait ─────────
            item(key = "artist_hero_portrait") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.00f to Color.Black,
                                        0.50f to Color.Black,
                                        0.76f to Color.Black.copy(alpha = 0.45f),
                                        0.92f to Color.Black.copy(alpha = 0.10f),
                                        1.00f to Color.Transparent
                                    )
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                ) {
                    TrackArtwork(
                        artworkUri = heroArtworkUri,
                        remoteImageUrl = artistPortraitUrl,
                        contentDescription = artistName,
                        iconSize = 64.dp,
                        showLightFrame = false,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // ── Artist Identity & Primary Actions on solid NomaBackground ──────
            item(key = "artist_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ArtistHorizontalMargin)
                ) {
                        Text(
                            text = if (isOnline) "ARTIST · DEEZER" else "ARTIST",
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.2.sp,
                            color = NomaOnSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = displayArtistName,
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 30.sp,
                            lineHeight = 36.sp,
                            fontWeight = FontWeight.Bold,
                            color = NomaOnSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        val statsParts = if (isOnline) {
                            buildList {
                                deezerProfile?.let { profile ->
                                    val fans = DeezerDiscoveryRepository.formatFanCount(profile.fanCount)
                                    if (fans.isNotEmpty()) add(fans)
                                    val count = if (ownReleases.isNotEmpty()) ownReleases.size else profile.albumCount
                                    if (count > 0) add("$count ${if (count == 1) "release" else "releases"}")
                                }
                            }
                        } else {
                            buildList {
                                if (ownReleases.isNotEmpty()) {
                                    add("${ownReleases.size} ${if (ownReleases.size == 1) "release" else "releases"}")
                                }
                                if (featuredAppearances.isNotEmpty()) {
                                    add("${featuredAppearances.size} ${if (featuredAppearances.size == 1) "feature" else "features"}")
                                }
                                add("${allArtistSongs.size} ${if (allArtistSongs.size == 1) "track" else "tracks"}")
                                if (totalDurationLabel.isNotBlank()) {
                                    add(totalDurationLabel)
                                }
                            }
                        }
                        if (statsParts.isNotEmpty()) {
                            Text(
                                text = statsParts.joinToString(" · "),
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 12.sp,
                                color = NomaOnSurfaceVariant
                            )
                        }

                        if (!isOnline) {
                            Spacer(modifier = Modifier.height(18.dp))

                            // Play & Shuffle buttons (local library only)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .clickable(enabled = allArtistSongs.isNotEmpty()) {
                                            if (isArtistActive) {
                                                playerViewModel?.togglePlayPause()
                                            } else {
                                                playerViewModel?.playQueue(
                                                    allArtistSongs,
                                                    0,
                                                    RecentlyPlayedType.TRACK,
                                                    null,
                                                    enableShuffle = false
                                                )
                                            }
                                        },
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isArtistPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = Color(0xFF111113),
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isArtistPlaying) "Pause" else "Play",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF111113)
                                    )
                                }

                                val isArtistShuffled = isArtistActive && isShuffleEnabled
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(CircleShape)
                                        .background(CollectionAmbientSolidButton)
                                        .then(
                                            if (isArtistShuffled) {
                                                Modifier.border(1.5.dp, Color.White, CircleShape)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable(enabled = allArtistSongs.isNotEmpty()) {
                                            if (isArtistActive) {
                                                playerViewModel?.toggleShuffle()
                                            } else {
                                                playerViewModel?.playQueue(
                                                    allArtistSongs,
                                                    0,
                                                    RecentlyPlayedType.TRACK,
                                                    null,
                                                    enableShuffle = true
                                                )
                                            }
                                        },
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isArtistShuffled) Icons.Default.ShuffleOn else Icons.Default.Shuffle,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Shuffle",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))
                }
            }

            if (isOnline && isLoadingOnline) {
                item(key = "online_artist_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = NomaOnSurface,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            // ── Compact Tracks Section (Local Artist) ────────────────────────
            if (!isOnline && allArtistSongs.isNotEmpty()) {
                val displayedTracks = if (showAllTracks) allArtistSongs else allArtistSongs.take(4)

                item(key = "local_tracks_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ArtistHorizontalMargin),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tracks",
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = NomaOnSurface
                        )
                        if (allArtistSongs.size > 4) {
                            Text(
                                text = if (showAllTracks) "Show Less" else "View All",
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NomaOnSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showAllTracks = !showAllTracks }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                itemsIndexed(
                    items = displayedTracks,
                    key = { index, song -> "local_track_${song.id}_$index" }
                ) { index, song ->
                    val isThisSongPlaying = currentSong?.id == song.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isThisSongPlaying) {
                                    Modifier.background(CollectionAmbientCardFill)
                                } else {
                                    Modifier
                                }
                            )
                            .clickable {
                                playerViewModel?.playQueue(
                                    allArtistSongs,
                                    index,
                                    RecentlyPlayedType.TRACK,
                                    null,
                                    enableShuffle = false
                                )
                            }
                            .padding(horizontal = ArtistHorizontalMargin, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TrackArtwork(
                            artworkUri = song.albumArtUri,
                            remoteImageUrl = null,
                            contentDescription = song.displayTitle,
                            iconSize = 20.dp,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = song.displayTitle,
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isThisSongPlaying) NomaOnSurface else NomaOnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = song.album,
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 12.sp,
                                color = NomaOnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = song.formattedDuration(),
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 12.sp,
                            color = NomaOnSurfaceVariant
                        )
                    }
                }

                item(key = "local_tracks_spacer") {
                    Spacer(modifier = Modifier.height(22.dp))
                }
            }

            // ── Top 5 Tracks Slot (Online Deezer Artist Only — Hidden for Local) ─
            if (isOnline && onlineTopTracks.isNotEmpty()) {
                item(key = "online_top_tracks_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ArtistHorizontalMargin),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Top Tracks",
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = NomaOnSurface
                        )
                        Text(
                            text = "30s previews",
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 11.5.sp,
                            color = NomaOnSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                itemsIndexed(
                    items = onlineTopTracks,
                    key = { index, track -> "top_track_${track.id}_$index" }
                ) { index, track ->
                    val isPreviewing = previewTrackId == track.id
                    val isNextPreviewing = index < onlineTopTracks.lastIndex && previewTrackId == onlineTopTracks[index + 1].id
                    OnlinePreviewTrackRow(
                        track = track,
                        isPreviewing = isPreviewing,
                        previewProgress = if (isPreviewing) previewProgress else 0f,
                        isBuffering = isPreviewing && isPreviewBuffering,
                        showDivider = index < onlineTopTracks.lastIndex && !isPreviewing && !isNextPreviewing,
                        leadingIndex = index + 1,
                        showAlbumInSubtitle = true,
                        horizontalMargin = ArtistHorizontalMargin,
                        onTogglePreview = { playerViewModel?.togglePreview(track) },
                        onAcquire = { onAcquire(track.toAcquireScreen()) }
                    )
                }

                item(key = "online_top_tracks_spacer") {
                    Spacer(modifier = Modifier.height(22.dp))
                }
            }

            // ── Discography Section (2x2 Grid with View All) ─────────────────
            if (ownReleases.isNotEmpty()) {
                val displayedReleases = if (showAllDiscography) ownReleases else ownReleases.take(4)
                val discographyRows = displayedReleases.chunked(2)

                item(key = "discography_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ArtistHorizontalMargin),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Discography",
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = NomaOnSurface
                            )
                            Text(
                                text = "${ownReleases.size}",
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = NomaOnSurfaceVariant
                            )
                        }
                        if (ownReleases.size > 4) {
                            Text(
                                text = if (showAllDiscography) "Show Less" else "View All",
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NomaOnSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showAllDiscography = !showAllDiscography }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                itemsIndexed(
                    items = discographyRows,
                    key = { rowIdx, row -> "discog_row_${rowIdx}_${row.first().deezerAlbumId ?: row.first().title}" }
                ) { rowIdx, rowReleases ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ArtistHorizontalMargin),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowReleases.forEach { release ->
                            val isReleaseActive = !isOnline && currentSong != null && release.songs.any { it.id == currentSong?.id }
                            val isReleasePlaying = isReleaseActive && isPlaying
                            val resolvedYear = extractReleaseYear(
                                dateText = release.releaseDateText ?: releaseDatesByAlbum[release.title],
                                fallbackYear = release.year
                            )

                            DiscographyGridCard(
                                release = release,
                                yearLabel = resolvedYear,
                                isPlayingThisRelease = isReleasePlaying,
                                onOpenRelease = { onOpenAlbum(release.title, release.deezerAlbumId) },
                                onPlayPauseRelease = {
                                    if (!isOnline) {
                                        if (isReleaseActive) {
                                            playerViewModel?.togglePlayPause()
                                        } else {
                                            playerViewModel?.playQueue(
                                                release.songs,
                                                0,
                                                RecentlyPlayedType.ALBUM,
                                                release.title,
                                                enableShuffle = false
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowReleases.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                    if (rowIdx < discographyRows.lastIndex) {
                        Spacer(modifier = Modifier.height(14.dp))
                    } else {
                        Spacer(modifier = Modifier.height(18.dp))
                    }
                }
            }

            // ── Featured In Section (Clean divider-separated track list) ─────
            if (featuredAppearances.isNotEmpty()) {
                val featuredSongsList = featuredAppearances.map { it.song }

                item(key = "featured_in_header") {
                    if (ownReleases.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ArtistHorizontalMargin),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Featured in",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = NomaOnSurface
                        )
                        Text(
                            text = "${featuredAppearances.size} ${if (featuredAppearances.size == 1) "track" else "tracks"}",
                            fontSize = 12.sp,
                            color = NomaOnSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                itemsIndexed(
                    items = featuredAppearances,
                    key = { index, app -> "feat_${app.song.id}_$index" }
                ) { index, appearance ->
                    val isCurrent = currentSong?.id == appearance.song.id
                    val isNextCurrent = index < featuredAppearances.lastIndex &&
                        currentSong?.id == featuredAppearances[index + 1].song.id
                    FeaturedAppearanceRow(
                        appearance = appearance,
                        isCurrent = isCurrent,
                        isPlaying = isPlaying,
                        showDivider = index < featuredAppearances.lastIndex && !isCurrent && !isNextCurrent,
                        onClick = {
                            if (isCurrent) {
                                onOpenNowPlaying()
                            } else {
                                playerViewModel?.playQueue(
                                    featuredSongsList,
                                    index,
                                    RecentlyPlayedType.TRACK,
                                    null,
                                    enableShuffle = false
                                )
                            }
                        }
                    )
                }
            }

            // ── Verified Artist About Section ────────────────────────────────
            artistAbout?.let { about ->
                item(key = "artist_about_section") {
                    ArtistAboutSection(about = about)
                }
            }
        }

        // Floating back pill (no collapsed scroll header bar)
        CollectionTopBar(
            title = displayArtistName,
            collapseFraction = topBarCollapse,
            onBack = onBack,
            alwaysDark = true,
            showCollapsedHeader = false,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Bottom floating media player when a track is loaded/playing (dark smoked glass over ambient)
        CollectionMiniPlayer(
            currentSong = currentSong,
            isPlaying = isPlaying,
            audioOutput = audioOutput,
            onTogglePlayPause = { playerViewModel?.togglePlayPause() },
            onSkipNext = { playerViewModel?.skipNext() },
            onOpenNowPlaying = onOpenNowPlaying,
            visible = currentSong != null && !isMiniPlayerDismissed,
            forceDarkStyle = true,
            onDismiss = { playerViewModel?.dismissMiniPlayer() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = navBarBottom + 12.dp)
        )
    }
}

@Composable
private fun DiscographyGridCard(
    release: ArtistRelease,
    yearLabel: String?,
    isPlayingThisRelease: Boolean,
    onOpenRelease: () -> Unit,
    onPlayPauseRelease: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOnlineRelease = release.source == MediaSource.DEEZER
    val typeAndYear = remember(release.releaseKind, yearLabel) {
        if (!yearLabel.isNullOrBlank()) "$yearLabel · ${release.releaseKind}" else release.releaseKind
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenRelease)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
        ) {
            TrackArtwork(
                artworkUri = release.artworkUri,
                remoteImageUrl = release.remoteArtworkUrl,
                contentDescription = release.title,
                iconSize = 40.dp,
                modifier = Modifier.fillMaxSize()
            )

            if (isPlayingThisRelease) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(percent = 30))
                        .background(Color.Black.copy(alpha = 0.58f))
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    AnimatedEqualizerBars(isPlaying = true, color = Color.White)
                }
            }
        }

        Spacer(modifier = Modifier.height(7.dp))

        Text(
            text = release.title,
            fontFamily = PlusJakartaSansFamily,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = typeAndYear,
            fontFamily = PlusJakartaSansFamily,
            fontSize = 11.5.sp,
            color = NomaOnSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DiscographyReleaseCard(
    release: ArtistRelease,
    releaseDateLabel: String?,
    isPlayingThisRelease: Boolean,
    onOpenRelease: () -> Unit,
    onPlayPauseRelease: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardStyle = rememberHomeCardStyle()
    val isOnlineRelease = release.source == MediaSource.DEEZER
    val isLossless = release.codec in setOf("FLAC", "ALAC", "WAV", "DSD")
    val formatBadge = if (isLossless) "Lossless · ${release.codec}" else release.codec
    val durationLabel = remember(release.totalDurationMs) {
        if (release.totalDurationMs > 0L) formatDurationMinutes(release.totalDurationMs) else ""
    }
    val effectiveTrackCount = release.trackCountOverride ?: release.songs.size
    val tracksSummary = remember(effectiveTrackCount, durationLabel) {
        if (effectiveTrackCount > 0) {
            val countText = "$effectiveTrackCount ${if (effectiveTrackCount == 1) "track" else "tracks"}"
            if (durationLabel.isNotBlank()) "$countText · $durationLabel" else countText
        } else {
            "—"
        }
    }
    val formatDetail = remember(release.codec, release.avgBitrateKbps) {
        if (release.avgBitrateKbps != null) "${release.codec} · ${release.avgBitrateKbps} kbps"
        else release.codec
    }
    val sizeDetail = remember(release.totalSizeBytes) {
        if (release.totalSizeBytes > 0L) {
            val mb = release.totalSizeBytes / (1024.0 * 1024.0)
            if (mb >= 100.0) String.format(Locale.US, "%.0f MB", mb)
            else String.format(Locale.US, "%.1f MB", mb)
        } else null
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CollectionAmbientCardFill)
            .border(0.75.dp, CollectionAmbientCardBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenRelease)
    ) {
        // ── Cover Art Highlight (matching Home's Currently Playing card) ─────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(13.dp))
        ) {
            TrackArtwork(
                artworkUri = release.artworkUri,
                remoteImageUrl = release.remoteArtworkUrl,
                contentDescription = release.title,
                iconSize = 56.dp,
                modifier = Modifier.fillMaxSize()
            )

            // Subtle bottom vignette for depth
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.28f))
                        )
                    )
            )

            // Top-left release type badge (Album / EP / Single)
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(percent = 30))
                    .background(Color.Black.copy(alpha = 0.56f))
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isPlayingThisRelease) {
                    AnimatedEqualizerBars(isPlaying = true, color = Color.White)
                }
                Text(
                    text = release.releaseKind,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }

            // Top-right format badge (local library only)
            if (!isOnlineRelease && formatBadge.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(percent = 30))
                        .background(Color.Black.copy(alpha = 0.56f))
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = formatBadge,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }

            // Bottom-right quick Play/Pause button on cover art (local library only)
            if (!isOnlineRelease) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f))
                        .clickable(onClick = onPlayPauseRelease),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlayingThisRelease) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlayingThisRelease) "Pause release" else "Play release",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // ── Release Identity & Plain-Text Specs ──────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 16.dp)
        ) {
            Text(
                text = release.title,
                fontSize = 19.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                color = NomaOnSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = release.artistCredit,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(14.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.75.dp)
                    .background(NomaOutlineVariant.copy(alpha = 0.28f))
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Plain-text 2-column metadata grid (matching Home's Currently Playing card)
            val specs = if (isOnlineRelease) {
                buildList<Pair<String, String>> {
                    add("Release" to (releaseDateLabel ?: "—"))
                    if (effectiveTrackCount > 0) {
                        add("Tracks" to tracksSummary)
                    } else {
                        add("Type" to release.releaseKind)
                    }
                }
            } else {
                buildList<Pair<String, String>> {
                    add("Release" to (releaseDateLabel ?: "—"))
                    add("Tracks" to tracksSummary)
                    add("Format" to formatDetail)
                    if (!release.genre.isNullOrBlank()) {
                        add("Genre" to release.genre)
                    } else if (sizeDetail != null) {
                        add("Size" to sizeDetail)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                specs.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        pair.forEach { (label, value) ->
                            ReleaseSpecItem(
                                label = label,
                                value = value,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Featuring artists (shown whenever this release has guest credits)
            if (release.featuredArtists.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Featuring",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = NomaOnSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = release.featuredArtists.joinToString(", "),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NomaOnSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ReleaseSpecItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = NomaOnSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = NomaOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FeaturedAppearanceRow(
    appearance: FeaturedAppearance,
    isCurrent: Boolean,
    isPlaying: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isCurrent) {
                        Modifier.background(CollectionAmbientCardFill)
                    } else {
                        Modifier
                    }
                )
                .clickable(onClick = onClick)
                .padding(horizontal = ArtistHorizontalMargin, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                TrackArtwork(
                    artworkUri = appearance.song.albumArtUri,
                    contentDescription = appearance.song.displayTitle,
                    iconSize = 18.dp,
                    modifier = Modifier.fillMaxSize()
                )
                if (isCurrent) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.48f)),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedEqualizerBars(isPlaying = isPlaying, color = Color.White)
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = appearance.song.displayTitle,
                    fontSize = 13.5.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    color = NomaOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = appearance.albumCreator,
                    fontSize = 11.5.sp,
                    color = NomaOnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = appearance.song.formattedDuration(),
                fontSize = 11.5.sp,
                color = NomaOnSurfaceVariant
            )
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ArtistHorizontalMargin)
                    .height(0.6.dp)
                    .background(NomaOutlineVariant.copy(alpha = 0.28f))
            )
        }
    }
}

private fun formatDurationMinutes(durationMs: Long): String {
    val totalMinutes = (durationMs / 60_000L).coerceAtLeast(1L)
    return if (totalMinutes >= 60L) {
        val h = totalMinutes / 60L
        val m = totalMinutes % 60L
        if (m == 0L) "$h hr" else "$h hr $m min"
    } else {
        "$totalMinutes min"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArtistAboutSection(about: ArtistAbout) {
    var expanded by remember(about) { mutableStateOf(false) }
    var canExpand by remember(about) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ArtistHorizontalMargin)
            .padding(top = 26.dp, bottom = 12.dp)
    ) {
        Text(
            text = "About",
            fontFamily = PlusJakartaSansFamily,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = NomaOnSurface
        )

        if (about.summary.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = about.summary,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                color = NomaOnSurfaceVariant,
                textAlign = TextAlign.Justify,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { result ->
                    if (!expanded) {
                        canExpand = result.hasVisualOverflow
                    }
                }
            )

            if (canExpand || expanded) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (expanded) "Show less" else "Read more",
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NomaOnSurface,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { expanded = !expanded }
                        .padding(vertical = 2.dp)
                )
            }
        }

        if (!about.origin.isNullOrBlank() || !about.activeYears.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (!about.origin.isNullOrBlank()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ORIGIN",
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            color = NomaOnSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = about.origin,
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = NomaOnSurface
                        )
                    }
                }
                if (!about.activeYears.isNullOrBlank()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ACTIVE",
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            color = NomaOnSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = about.activeYears,
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = NomaOnSurface
                        )
                    }
                }
            }
        }

        if (about.tags.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "GENRES",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                color = NomaOnSurfaceVariant
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = about.tags.joinToString(" · "),
                fontFamily = PlusJakartaSansFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurface
            )
        }
    }
}
