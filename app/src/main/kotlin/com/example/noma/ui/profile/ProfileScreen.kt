package com.example.noma.ui.profile

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.noma.NomaScreen
import com.example.noma.data.Song
import com.example.noma.player.PlayerViewModel
import com.example.noma.player.RecentlyPlayedEntry
import com.example.noma.player.SongPlayStats
import com.example.noma.ui.components.nomaLightShadow
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaCardSurface
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant
import com.example.noma.ui.theme.NomaSurfaceContainer
import com.example.noma.ui.theme.NomaThemeMode
import com.example.noma.ui.theme.PlusJakartaSansFamily
import com.example.noma.ui.theme.currentNomaThemeMode
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

private val HorizontalMargin = 20.dp

private val TabularNumeralStyle = TextStyle(
    fontFamily = PlusJakartaSansFamily,
    fontFeatureSettings = "tnum"
)

@Composable
fun ProfileScreen(
    onNavigate: (NomaScreen) -> Unit,
    playerViewModel: PlayerViewModel? = null,
    scrollState: ScrollState = rememberScrollState()
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val profileImageUri by playerViewModel?.profileImageUri?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(null) }
    val savedUserName by playerViewModel?.userName?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf("") }
    val allSongs by playerViewModel?.songs?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptyList()) }
    val recentlyPlayed by playerViewModel?.recentlyPlayed?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptyList()) }
    val songPlayStats by playerViewModel?.songPlayStats?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptyMap()) }
    val favoriteSongIds by playerViewModel?.favoriteSongIds?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptyList()) }

    var draftName by remember(savedUserName) { mutableStateOf(savedUserName) }
    var isEditingName by remember { mutableStateOf(false) }

    LaunchedEffect(scrollState) {
        var prevOffset = scrollState.value
        var accumulatedDelta = 0
        snapshotFlow { scrollState.value }.collect { offset ->
            if (offset == prevOffset) return@collect
            if (offset < 40) {
                accumulatedDelta = 0
                playerViewModel?.setDockExpanded(false)
            } else {
                val delta = offset - prevOffset
                if ((delta > 0 && accumulatedDelta < 0) || (delta < 0 && accumulatedDelta > 0)) {
                    accumulatedDelta = 0
                }
                accumulatedDelta += delta
                if (accumulatedDelta > 56) {
                    playerViewModel?.setDockExpanded(true)
                    accumulatedDelta = 0
                } else if (accumulatedDelta < -56) {
                    playerViewModel?.setDockExpanded(false)
                    accumulatedDelta = 0
                }
            }
            prevOffset = offset
        }
    }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            playerViewModel?.updateProfileImage(uri) { success ->
                Toast.makeText(
                    context,
                    if (success) "Profile picture updated" else "Could not update profile picture",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val stats = remember(allSongs, recentlyPlayed, songPlayStats, favoriteSongIds) {
        computeProfileStats(allSongs, recentlyPlayed, songPlayStats, favoriteSongIds)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NomaBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = HorizontalMargin)
                .padding(top = statusBarTop + 68.dp, bottom = 148.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // 1. Profile Identity Header
            EditorialProfileIdentityHeader(
                profileImageUri = profileImageUri,
                savedUserName = savedUserName,
                draftName = draftName,
                isEditingName = isEditingName,
                onPickAvatar = {
                    avatarPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onToggleEditName = {
                    if (isEditingName) {
                        draftName = savedUserName
                        focusManager.clearFocus()
                        isEditingName = false
                    } else {
                        draftName = savedUserName
                        isEditingName = true
                    }
                },
                onDraftNameChange = { draftName = it },
                onSaveName = {
                    playerViewModel?.updateUserName(draftName)
                    focusManager.clearFocus()
                    isEditingName = false
                    Toast.makeText(context, "Name saved", Toast.LENGTH_SHORT).show()
                }
            )

            MinimalistHairlineDivider()

            // 2. Listening Statistics (Asymmetric Hero)
            ListeningStatisticsSection(
                allTimeHours = stats.allTimeHours,
                monthHours = stats.monthHours,
                yearHours = stats.yearHours
            )

            MinimalistHairlineDivider()

            // 3. Weekly Listening (Rounded Vertical Bar Chart + Tooltip)
            WeeklyListeningSection(
                weeklyDays = stats.weeklyDays,
                weeklyTotalHours = stats.weeklyTotalHours
            )

            // 4. Genre Breakdown (Segmented Bar + 2-Col Legend)
            if (stats.genres.isNotEmpty()) {
                MinimalistHairlineDivider()
                GenreBreakdownSection(genres = stats.genres)
            }

            // 5. Top Artist (Framed Portrait Left, Text Right)
            if (stats.topArtistName != null) {
                MinimalistHairlineDivider()
                TopArtistRow(
                    artistName = stats.topArtistName,
                    subtitle = stats.topArtistSubtitle,
                    artUri = stats.topArtistArtUri,
                    onClick = { onNavigate(NomaScreen.Artist(name = stats.topArtistName)) }
                )
            }

            // 6. Favorite Track This Month (Right-aligned Text Left, Framed Cover Right)
            if (stats.favoriteTrack != null) {
                MinimalistHairlineDivider()
                FavoriteTrackRow(
                    song = stats.favoriteTrack,
                    playCount = stats.favoriteTrackPlayCount,
                    onClick = { playerViewModel?.play(stats.favoriteTrack) }
                )
            }
        }
    }
}

private data class WeeklyDayStat(
    val label: String,
    val hours: Double,
    val fraction: Float
)

private data class GenreStat(
    val name: String,
    val percentage: Int,
    val fraction: Float
)

private data class ProfileEditorialStats(
    val allTimeHours: Double,
    val yearHours: Double,
    val monthHours: Double,
    val weeklyDays: List<WeeklyDayStat>,
    val weeklyTotalHours: Double,
    val genres: List<GenreStat>,
    val topArtistName: String?,
    val topArtistSubtitle: String,
    val topArtistArtUri: Uri?,
    val favoriteTrack: Song?,
    val favoriteTrackPlayCount: Int
)

private fun computeProfileStats(
    allSongs: List<Song>,
    recentlyPlayed: List<RecentlyPlayedEntry>,
    songPlayStats: Map<Long, SongPlayStats>,
    favoriteSongIds: List<Long>
): ProfileEditorialStats {
    val nowCal = Calendar.getInstance()
    val currentYear = nowCal.get(Calendar.YEAR)
    val currentMonth = nowCal.get(Calendar.MONTH)
    val sevenDaysAgoMs = nowCal.timeInMillis - 7L * 24L * 60L * 60L * 1000L

    val songsById = allSongs.associateBy { it.id }

    // Genuine listening time from persisted per-song play counts (never raw library disk duration)
    val trackedAllTimeMs = songPlayStats.entries.sumOf { (songId, stat) ->
        val dur = songsById[songId]?.duration ?: 0L
        dur * stat.playCount.coerceAtLeast(0)
    }
    val recentTotalMs = recentlyPlayed.sumOf { it.song.duration }
    val allTimeHours = maxOf(trackedAllTimeMs, recentTotalMs) / 3_600_000.0

    val entryCal = Calendar.getInstance()
    var yearMs = 0L
    var monthMs = 0L
    val statsCountedYearIds = HashSet<Long>()
    val statsCountedMonthIds = HashSet<Long>()

    songPlayStats.forEach { (songId, stat) ->
        val dur = songsById[songId]?.duration ?: return@forEach
        if (stat.lastPlayedAtMs > 0L && stat.playCount > 0) {
            entryCal.timeInMillis = stat.lastPlayedAtMs
            val y = entryCal.get(Calendar.YEAR)
            val m = entryCal.get(Calendar.MONTH)
            if (y == currentYear) {
                yearMs += dur * stat.playCount
                statsCountedYearIds.add(songId)
                if (m == currentMonth) {
                    monthMs += dur * stat.playCount
                    statsCountedMonthIds.add(songId)
                }
            }
        }
    }
    // Include any recently played tracks not yet reflected in songPlayStats
    recentlyPlayed.forEach { entry ->
        if (entry.playedAtMs > 0L) {
            entryCal.timeInMillis = entry.playedAtMs
            val y = entryCal.get(Calendar.YEAR)
            val m = entryCal.get(Calendar.MONTH)
            if (y == currentYear && entry.song.id !in statsCountedYearIds) {
                yearMs += entry.song.duration
            }
            if (y == currentYear && m == currentMonth && entry.song.id !in statsCountedMonthIds) {
                monthMs += entry.song.duration
            }
        }
    }
    val yearHours = (yearMs / 3_600_000.0).coerceIn(0.0, allTimeHours)
    val monthHours = (monthMs / 3_600_000.0).coerceIn(0.0, yearHours)

    val dayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val dayBuckets = DoubleArray(7)
    if (recentlyPlayed.isNotEmpty()) {
        val cal = Calendar.getInstance()
        recentlyPlayed.forEach { entry ->
            if (entry.playedAtMs >= sevenDaysAgoMs) {
                cal.timeInMillis = entry.playedAtMs
                val dayIdx = when (cal.get(Calendar.DAY_OF_WEEK)) {
                    Calendar.MONDAY -> 0
                    Calendar.TUESDAY -> 1
                    Calendar.WEDNESDAY -> 2
                    Calendar.THURSDAY -> 3
                    Calendar.FRIDAY -> 4
                    Calendar.SATURDAY -> 5
                    else -> 6
                }
                dayBuckets[dayIdx] += entry.song.duration / 3_600_000.0
            }
        }
    }
    val maxBucket = dayBuckets.maxOrNull()?.coerceAtLeast(0.01) ?: 1.0
    val weeklyDays = dayLabels.mapIndexed { idx, label ->
        val h = dayBuckets[idx]
        WeeklyDayStat(
            label = label,
            hours = h,
            fraction = (h / maxBucket).toFloat().coerceIn(0f, 1f)
        )
    }
    val weeklyTotalHours = dayBuckets.sum()

    // Genre breakdown: top 3 named genres + "Other" (remaining named + untagged) so bar & legend always sum to 100%
    val genres = if (allSongs.isNotEmpty()) {
        val totalDurationMs = allSongs.sumOf { it.duration }.coerceAtLeast(1L)
        val namedByGenre = allSongs
            .mapNotNull { song ->
                val clean = song.genre?.trim()?.takeIf { it.isNotEmpty() && !it.equals("Other", ignoreCase = true) }
                if (clean != null) clean to song.duration else null
            }
            .groupBy({ it.first }, { it.second })
            .map { (name, durs) -> name to durs.sum() }
            .sortedByDescending { it.second }

        val buckets = mutableListOf<Pair<String, Long>>()
        if (namedByGenre.size <= 4) {
            buckets.addAll(namedByGenre)
            val accountedMs = buckets.sumOf { it.second }
            val untaggedMs = (totalDurationMs - accountedMs).coerceAtLeast(0L)
            if (untaggedMs > 0L) {
                if (buckets.size == 4) {
                    val fourth = buckets.removeAt(3)
                    buckets.add("Other" to (fourth.second + untaggedMs))
                } else {
                    buckets.add("Other" to untaggedMs)
                }
            }
        } else {
            buckets.addAll(namedByGenre.take(3))
            val topThreeMs = buckets.sumOf { it.second }
            val otherMs = (totalDurationMs - topThreeMs).coerceAtLeast(0L)
            if (otherMs > 0L) {
                buckets.add("Other" to otherMs)
            }
        }

        // Largest-remainder rounding so integer percentages always sum to exactly 100%
        val exactPcts = buckets.map { (_, durMs) -> (durMs * 100.0) / totalDurationMs }
        val floored = exactPcts.map { it.toInt() }.toMutableList()
        var remainder = 100 - floored.sum()
        val order = exactPcts.indices.sortedByDescending { exactPcts[it] - floored[it] }
        for (idx in order) {
            if (remainder <= 0) break
            floored[idx] += 1
            remainder -= 1
        }
        buckets.mapIndexed { idx, (name, durMs) ->
            GenreStat(
                name = name,
                percentage = floored[idx].coerceAtLeast(0),
                fraction = (durMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
            )
        }.filter { it.percentage > 0 }
    } else {
        emptyList()
    }

    // Top Artist: rank by total plays when play stats exist, otherwise by library track count
    val validSongs = allSongs.filter { it.artist.isNotBlank() && !it.artist.equals("<unknown>", ignoreCase = true) }
    val artistGroups = validSongs.groupBy { it.artist.trim() }
    val topByPlays = artistGroups
        .map { (name, songs) ->
            Triple(name, songs.sumOf { songPlayStats[it.id]?.playCount ?: 0 }, songs)
        }
        .filter { it.second > 0 }
        .maxByOrNull { it.second }

    val topArtistName: String?
    val topArtistSubtitle: String
    val topArtistArtUri: Uri?
    if (topByPlays != null) {
        topArtistName = topByPlays.first
        val plays = topByPlays.second
        topArtistSubtitle = if (plays == 1) "1 play" else "$plays plays"
        topArtistArtUri = topByPlays.third.firstOrNull { it.albumArtUri != null }?.albumArtUri
    } else {
        val topByTracks = artistGroups.maxByOrNull { it.value.size }
        topArtistName = topByTracks?.key
        val tracks = topByTracks?.value?.size ?: 0
        topArtistSubtitle = if (tracks == 1) "1 track" else "$tracks tracks"
        topArtistArtUri = topByTracks?.value?.firstOrNull { it.albumArtUri != null }?.albumArtUri
    }

    // Favorite Track This Month: highest play count in current month, falling back to overall top/recent
    val topThisMonth = songPlayStats.entries
        .mapNotNull { (songId, stat) ->
            val song = songsById[songId] ?: return@mapNotNull null
            if (stat.playCount <= 0 || stat.lastPlayedAtMs <= 0L) return@mapNotNull null
            entryCal.timeInMillis = stat.lastPlayedAtMs
            val inThisMonth = entryCal.get(Calendar.YEAR) == currentYear && entryCal.get(Calendar.MONTH) == currentMonth
            if (inThisMonth) song to stat.playCount else null
        }
        .maxByOrNull { it.second }

    val favSong = topThisMonth?.first
        ?: songPlayStats.entries
            .mapNotNull { (id, st) -> songsById[id]?.let { it to st.playCount } }
            .maxByOrNull { it.second }?.first
        ?: recentlyPlayed.firstOrNull()?.song
        ?: favoriteSongIds.firstOrNull()?.let { favId -> songsById[favId] }
        ?: allSongs.firstOrNull()
    val favSongPlays = if (favSong != null) {
        maxOf(
            songPlayStats[favSong.id]?.playCount ?: 0,
            recentlyPlayed.count { it.song.id == favSong.id }
        )
    } else {
        0
    }

    return ProfileEditorialStats(
        allTimeHours = allTimeHours,
        yearHours = yearHours,
        monthHours = monthHours,
        weeklyDays = weeklyDays,
        weeklyTotalHours = weeklyTotalHours,
        genres = genres,
        topArtistName = topArtistName,
        topArtistSubtitle = topArtistSubtitle,
        topArtistArtUri = topArtistArtUri,
        favoriteTrack = favSong,
        favoriteTrackPlayCount = favSongPlays
    )
}

private fun formatHours(hours: Double): String {
    return when {
        hours >= 100.0 -> String.format(Locale.US, "%,.0f hrs", hours)
        hours > 0.0 -> String.format(Locale.US, "%.1f hrs", hours)
        else -> "0 hrs"
    }
}

@Composable
private fun MinimalistHairlineDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(NomaOutlineVariant.copy(alpha = 0.22f))
    )
}

// ── 1. Profile Identity Header ───────────────────────────────────────────────

@Composable
private fun EditorialProfileIdentityHeader(
    profileImageUri: Uri?,
    savedUserName: String,
    draftName: String,
    isEditingName: Boolean,
    onPickAvatar: () -> Unit,
    onToggleEditName: () -> Unit,
    onDraftNameChange: (String) -> Unit,
    onSaveName: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .aspectRatio(1f)
                    .clip(CircleShape)
                    .background(NomaSurfaceContainer)
                    .border(1.dp, NomaOutlineVariant.copy(alpha = 0.28f), CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onPickAvatar
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (profileImageUri != null) {
                    AsyncImage(
                        model = profileImageUri,
                        contentDescription = "Profile Picture",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = "Profile Picture",
                        tint = NomaOnSurfaceVariant,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Text(
                text = savedUserName.ifBlank { "Listener" },
                fontFamily = PlusJakartaSansFamily,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp,
                color = NomaOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleEditName),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "Edit display name",
                    tint = NomaOnSurface.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = isEditingName,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = onDraftNameChange,
                    placeholder = { Text("Display name", fontSize = 13.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { onSaveName() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NomaOnSurface.copy(alpha = 0.6f),
                        unfocusedBorderColor = NomaOutlineVariant.copy(alpha = 0.35f),
                        focusedTextColor = NomaOnSurface,
                        unfocusedTextColor = NomaOnSurface,
                        cursorColor = NomaOnSurface
                    ),
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(NomaOnSurface)
                        .clickable(onClick = onSaveName),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Save name",
                        tint = NomaBackground,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

// ── 2. Listening Statistics (Asymmetric Hero) ────────────────────────────────

@Composable
private fun ListeningStatisticsSection(
    allTimeHours: Double,
    monthHours: Double,
    yearHours: Double
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Listening Statistics",
            fontFamily = PlusJakartaSansFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = NomaOnSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1.1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = formatHours(allTimeHours),
                    style = TabularNumeralStyle.copy(
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                        color = NomaOnSurface
                    ),
                    maxLines = 1
                )
                Text(
                    text = "All-Time",
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 12.sp,
                    color = NomaOnSurfaceVariant
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.End
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "This Month",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 12.sp,
                        color = NomaOnSurfaceVariant
                    )
                    Text(
                        text = formatHours(monthHours),
                        style = TabularNumeralStyle.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NomaOnSurface
                        )
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "This Year",
                        fontFamily = PlusJakartaSansFamily,
                        fontSize = 12.sp,
                        color = NomaOnSurfaceVariant
                    )
                    Text(
                        text = formatHours(yearHours),
                        style = TabularNumeralStyle.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NomaOnSurface
                        )
                    )
                }
            }
        }
    }
}

// ── 3. Weekly Listening (Rounded Vertical Bar Chart + Tooltip) ───────────────

@Composable
private fun WeeklyListeningSection(
    weeklyDays: List<WeeklyDayStat>,
    weeklyTotalHours: Double
) {
    val defaultPeakIdx = remember(weeklyDays) {
        val peak = weeklyDays.indices.maxByOrNull { weeklyDays[it].hours } ?: 0
        if (weeklyDays.getOrNull(peak)?.hours ?: 0.0 > 0.0) peak else 4
    }
    var selectedIndex by remember(defaultPeakIdx) { mutableIntStateOf(defaultPeakIdx) }

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Weekly Listening",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurfaceVariant
            )
            Text(
                text = "${formatHours(weeklyTotalHours)} total",
                style = TabularNumeralStyle.copy(
                    fontSize = 12.sp,
                    color = NomaOnSurfaceVariant
                )
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Tooltip pill centered over the selected bar and clamped to row bounds (never clips)
            val selectedDay = weeklyDays.getOrNull(selectedIndex)
            Box(
                modifier = Modifier.fillMaxWidth()
            ) {
                if (selectedDay != null) {
                    val dayCount = weeklyDays.size.coerceAtLeast(1)
                    val isLight = currentNomaThemeMode == NomaThemeMode.LIGHT
                    Box(
                        modifier = Modifier
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(
                                    constraints.copy(minWidth = 0, minHeight = 0)
                                )
                                val totalW = constraints.maxWidth
                                val gapPx = 10.dp.roundToPx()
                                val barW = (totalW - gapPx * (dayCount - 1)).coerceAtLeast(1) / dayCount.toFloat()
                                val barCenterX = (selectedIndex * (barW + gapPx) + barW / 2f).roundToInt()
                                val x = (barCenterX - placeable.width / 2)
                                    .coerceIn(0, (totalW - placeable.width).coerceAtLeast(0))
                                layout(totalW, placeable.height) {
                                    placeable.placeRelative(x, 0)
                                }
                            }
                            .nomaLightShadow(RoundedCornerShape(6.dp), elevation = 2.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isLight) NomaCardSurface else NomaSurfaceContainer)
                            .border(
                                if (isLight) 0.75.dp else 1.dp,
                                if (isLight) Color.Black.copy(alpha = 0.08f) else NomaOutlineVariant.copy(alpha = 0.25f),
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${selectedDay.label} · ${formatHours(selectedDay.hours)}",
                            style = TabularNumeralStyle.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = NomaOnSurface
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Bars + day labels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                weeklyDays.forEachIndexed { idx, day ->
                    val isSelected = idx == selectedIndex
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { selectedIndex = idx },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(day.fraction.coerceAtLeast(0.28f))
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (isSelected) NomaOnSurface
                                        else NomaOnSurface.copy(alpha = 0.14f)
                                    )
                            )
                        }
                        Text(
                            text = day.label,
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) NomaOnSurface else NomaOnSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

// ── 4. Genre Breakdown (Segmented Bar + 2-Column Legend) ─────────────────────

@Composable
private fun GenreBreakdownSection(genres: List<GenreStat>) {
    val segmentAlphas = listOf(0.95f, 0.62f, 0.40f, 0.24f)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Genre Breakdown",
            fontFamily = PlusJakartaSansFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = NomaOnSurfaceVariant
        )

        // Single horizontal segmented progress bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            genres.forEachIndexed { idx, genre ->
                val weight = genre.fraction.coerceAtLeast(0.04f)
                Box(
                    modifier = Modifier
                        .weight(weight)
                        .fillMaxHeight()
                        .background(NomaOnSurface.copy(alpha = segmentAlphas.getOrElse(idx) { 0.24f }))
                )
            }
        }

        // 2-column legend grid
        val rows = genres.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEachIndexed { rowIdx, rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    rowItems.forEachIndexed { colIdx, item ->
                        val globalIdx = rowIdx * 2 + colIdx
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        NomaOnSurface.copy(alpha = segmentAlphas.getOrElse(globalIdx) { 0.24f })
                                    )
                            )
                            Text(
                                text = item.name,
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = NomaOnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${item.percentage}%",
                                style = TabularNumeralStyle.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = NomaOnSurfaceVariant
                                )
                            )
                        }
                    }
                    if (rowItems.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

// ── 5. Top Artist (Framed Portrait Left, Text Right) ─────────────────────────

@Composable
private fun TopArtistRow(
    artistName: String,
    subtitle: String,
    artUri: Uri?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Framed square portrait
        Box(
            modifier = Modifier
                .size(116.dp)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(4.dp))
                .background(NomaOnSurface)
                .padding(4.dp)
                .clip(RoundedCornerShape(2.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (artUri != null) {
                AsyncImage(
                    model = artUri,
                    contentDescription = artistName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(NomaSurfaceContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = NomaOnSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Top Artist",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurfaceVariant
            )
            Text(
                text = artistName,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                color = NomaOnSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = TabularNumeralStyle.copy(
                    fontSize = 12.5.sp,
                    color = NomaOnSurfaceVariant
                )
            )
        }
    }
}

// ── 6. Favorite Track This Month (Right-Aligned Text Left, Cover Right) ──────

@Composable
private fun FavoriteTrackRow(
    song: Song,
    playCount: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Favorite Track This Month",
                fontFamily = PlusJakartaSansFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = NomaOnSurfaceVariant,
                textAlign = TextAlign.End
            )
            Text(
                text = song.title,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                color = NomaOnSurface,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.artist,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 13.sp,
                color = NomaOnSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (playCount > 0) {
                Text(
                    text = if (playCount == 1) "1 play" else "$playCount plays",
                    style = TabularNumeralStyle.copy(
                        fontSize = 12.sp,
                        color = NomaOnSurfaceVariant
                    ),
                    textAlign = TextAlign.End
                )
            }
        }

        // Framed square cover art
        Box(
            modifier = Modifier
                .size(116.dp)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(4.dp))
                .background(NomaOnSurface)
                .padding(4.dp)
                .clip(RoundedCornerShape(2.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (song.albumArtUri != null) {
                AsyncImage(
                    model = song.albumArtUri,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(NomaSurfaceContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = NomaOnSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }
    }
}
