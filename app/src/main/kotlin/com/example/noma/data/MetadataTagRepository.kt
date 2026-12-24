package com.example.noma.data

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.kyant.taglib.Picture
import com.kyant.taglib.PropertyMap
import com.kyant.taglib.TagLib
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import kotlin.coroutines.resume
import kotlin.math.abs

data class EditableTrackTags(
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val date: String,
    val genre: String,
    val trackNumber: String,
    val embeddedCoverBytes: ByteArray?,
    val rawPropertyMap: PropertyMap = PropertyMap()
)

data class TagSuggestion(
    val value: String,
    val providers: List<String>,
    val contextNote: String? = null
) {
    val providerLabel: String
        get() {
            val base = providers.joinToString(", ")
            return if (!contextNote.isNullOrBlank()) "$base · $contextNote" else base
        }
    val hasConsensus: Boolean get() = providers.size >= 2
}

data class CoverSuggestion(
    val url: String,
    val provider: String
)

data class ProviderMatchSummary(
    val provider: String,
    val matchedTitle: String,
    val matchedArtist: String,
    val matchedAlbum: String?,
    val releaseDate: String?,
    val durationMs: Long?,
    val confidence: Int
)

/** Verified metadata used to auto-tag a freshly acquired track. */
data class EnrichedTrackMetadata(
    val provider: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val releaseDate: String?,
    val genre: String?,
    val trackNumber: String?,
    val coverUrl: String?
)

data class AggregatedTagSuggestions(
    val titles: List<TagSuggestion> = emptyList(),
    val artists: List<TagSuggestion> = emptyList(),
    val albums: List<TagSuggestion> = emptyList(),
    val albumArtists: List<TagSuggestion> = emptyList(),
    val releaseDates: List<TagSuggestion> = emptyList(),
    val genres: List<TagSuggestion> = emptyList(),
    val trackNumbers: List<TagSuggestion> = emptyList(),
    val covers: List<CoverSuggestion> = emptyList(),
    val matches: List<ProviderMatchSummary> = emptyList()
) {
    val respondedProviders: List<String> get() = matches.map { it.provider }
    val hasAnySuggestions: Boolean
        get() = titles.isNotEmpty() || artists.isNotEmpty() || albums.isNotEmpty() ||
            albumArtists.isNotEmpty() || releaseDates.isNotEmpty() || genres.isNotEmpty() ||
            trackNumbers.isNotEmpty() || covers.isNotEmpty()
}

private data class ScoredCandidate(
    val title: String,
    val artist: String,
    val album: String?,
    val albumArtist: String?,
    val releaseDate: String?,
    val genres: List<String>,
    val trackNumber: String?,
    val coverUrl: String?,
    val durationMs: Long?,
    val score: Int,
    val dateContext: String? = null,
    val rawId: Long = 0L,
    val rawSecondaryId: Long = 0L
)

private data class VerifiedProviderResult(
    val provider: String,
    val candidate: ScoredCandidate
)

sealed interface TagWriteResult {
    data object Success : TagWriteResult
    data class NeedsWritePermission(val intentSender: IntentSender) : TagWriteResult
    data class Error(val message: String) : TagWriteResult
}

object MetadataTagRepository {

    private val TITLE_PAREN_EXTRAS_REGEX = Regex(
        "\\s*[\\(\\[]\\s*(feat\\.?|ft\\.?|featuring|remaster(ed)?|deluxe|bonus|explicit|clean|official|audio|video|lyric)[^\\)\\]]*[\\)\\]]",
        RegexOption.IGNORE_CASE
    )
    private val TITLE_DASH_EXTRAS_REGEX = Regex(
        "\\s+-\\s+(remaster(ed)?|single version|album version|radio edit).*$",
        RegexOption.IGNORE_CASE
    )
    private val PRIMARY_ARTIST_SPLIT_REGEX = Regex(
        "\\s*(?:,|;|/|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\s+x\\s+|\\bwith\\b)\\s*",
        RegexOption.IGNORE_CASE
    )
    private val ALL_ARTIST_SPLIT_REGEX = Regex(
        "\\s*(?:,|;|/|&|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\s+x\\s+)\\s*",
        RegexOption.IGNORE_CASE
    )
    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val NON_WORD_SPACE_REGEX = Regex("[^\\p{L}\\p{N}\\s]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    private const val MAX_SUGGESTION_CACHE = 32
    private val suggestionCache = object : LinkedHashMap<String, AggregatedTagSuggestions>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AggregatedTagSuggestions>?): Boolean {
            return size > MAX_SUGGESTION_CACHE
        }
    }

    private data class MatchContext(
        val query: String,
        val hintTitle: String,
        val hintArtist: String,
        val hintAlbum: String,
        val hintDurationMs: Long,
        val isManualQuery: Boolean
    ) {
        val validHintTitle: String = hintTitle.trim().takeUnless { isPlaceholderTag(it) }.orEmpty()
        val validHintArtist: String = hintArtist.trim().takeUnless { isPlaceholderTag(it) }.orEmpty()
        val validHintAlbum: String = hintAlbum.trim().takeUnless { isPlaceholderTag(it) }.orEmpty()
        val primaryHintArtist: String = extractPrimaryArtist(validHintArtist)
        val queryTokens: Set<String> = tokenize(normalizeCore(query))
    }

    private val JUNK_KEYWORDS = listOf(
        "karaoke", "tribute", "lullaby", "8-bit", "chiptune", "originally performed",
        "made famous", "backing track", "ringtone", "sped up", "slowed + reverb",
        "slowed and reverb", "nightcore", "piano cover", "acoustic cover", "lofi cover",
        "lo-fi cover", "guitar cover", "cover version", "instrumental version",
        "music box", "midi version", "in the style of"
    )

    private val VARIANT_KEYWORDS = listOf(
        "live", "remix", "acoustic", "demo", "radio edit", "orchestral",
        "unplugged", "instrumental", "a cappella", "acapella", "extended mix",
        "club mix", "dub mix"
    )

    private val COMPILATION_KEYWORDS = listOf(
        "greatest hits", "best of", "anthology", "now that's what i call",
        "ultimate collection", "top hits", "hits of", "essential ", "various artists",
        "compilation", "megamix", "party hits", "summer hits", "workout hits",
        "karaoke", "tribute"
    )

    // Non-genre community tags commonly found on MusicBrainz
    private val NON_GENRE_MB_TAGS = setOf(
        "seen live", "favorite", "favorites", "favourite", "favourites", "my favorites",
        "american", "british", "english", "japanese", "korean", "chinese", "french",
        "german", "spanish", "swedish", "canadian", "australian", "italian", "russian",
        "indonesian", "usa", "uk", "us", "european", "asian", "latin america",
        "male vocalists", "female vocalists", "male vocalist", "female vocalist",
        "vocal", "vocals", "spotify", "youtube", "tiktok", "awesome", "beautiful",
        "good", "great", "love", "sad", "happy", "chill", "relax", "study", "sleep",
        "driving", "workout", "party", "summer", "winter", "night", "morning",
        "check out", "under 2000 listeners", "00s", "10s", "20s", "90s", "80s", "70s",
        "60s", "2000s", "2010s", "2020s", "1990s", "1980s", "1970s", "classic",
        "favorites", "liked", "best", "top", "hit", "single", "album", "ost",
        "explicit", "clean", "remastered", "cover", "live", "band", "solo"
    )

    /**
     * Detects non-Latin scripts (Japanese, Korean, Chinese, Cyrillic, Arabic, Thai, etc.)
     * so the Library Health Scanner can surface foreign-language tags for easy fixing.
     */
    fun hasNonLatinScript(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        return text.any { ch ->
            Character.isLetter(ch) && ch.code > 0x024F
        }
    }

    fun isMissingCoreInfo(song: Song): Boolean {
        return song.year == null ||
            song.genre.isNullOrBlank() ||
            song.album.isBlank() ||
            song.album.equals("Unknown Album", ignoreCase = true) ||
            song.artist.isBlank() ||
            song.artist.equals("Unknown Artist", ignoreCase = true)
    }

    suspend fun readTrackTags(context: Context, song: Song): EditableTrackTags = withContext(Dispatchers.IO) {
        val rawMap = PropertyMap()
        var coverBytes: ByteArray? = null

        runCatching {
            context.contentResolver.openFileDescriptor(song.uri, "r")?.use { pfd ->
                val dupFd = pfd.dup().detachFd()
                val meta = TagLib.getMetadata(dupFd, readPictures = true)
                if (meta != null) {
                    meta.propertyMap.forEach { (k, v) ->
                        rawMap[k] = v.copyOf()
                    }
                    val front = meta.pictures.firstOrNull {
                        it.pictureType.equals("Front Cover", ignoreCase = true)
                    } ?: meta.pictures.firstOrNull()
                    coverBytes = front?.data
                }
            }
        }

        fun tagFirst(vararg keys: String): String? {
            for (key in keys) {
                val entry = rawMap.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
                val value = entry?.value?.firstOrNull()?.trim()
                if (!value.isNullOrEmpty()) return value
            }
            return null
        }

        EditableTrackTags(
            title = tagFirst("TITLE") ?: song.title,
            artist = tagFirst("ARTIST") ?: song.artist,
            album = tagFirst("ALBUM") ?: song.album,
            albumArtist = tagFirst("ALBUMARTIST", "ALBUM ARTIST") ?: (song.albumArtist ?: ""),
            date = tagFirst("DATE", "YEAR", "ORIGINALDATE") ?: (song.year?.toString() ?: ""),
            genre = tagFirst("GENRE") ?: (song.genre ?: ""),
            trackNumber = tagFirst("TRACKNUMBER", "TRACK")?.substringBefore('/') ?: (song.trackNumber?.toString() ?: ""),
            embeddedCoverBytes = coverBytes,
            rawPropertyMap = rawMap
        )
    }

    suspend fun writeTrackTags(
        context: Context,
        song: Song,
        edited: EditableTrackTags,
        newCoverJpegBytes: ByteArray? = null
    ): TagWriteResult = withContext(Dispatchers.IO) {
        try {
            val updatedMap = PropertyMap()
            edited.rawPropertyMap.forEach { (k, v) ->
                updatedMap[k] = v.copyOf()
            }

            fun setOrRemove(canonicalKey: String, value: String, vararg aliasKeys: String) {
                val toDelete = updatedMap.keys.filter { existing ->
                    existing.equals(canonicalKey, ignoreCase = true) ||
                        aliasKeys.any { existing.equals(it, ignoreCase = true) }
                }
                toDelete.forEach { updatedMap.remove(it) }
                val clean = value.trim()
                if (clean.isNotEmpty()) {
                    updatedMap[canonicalKey] = arrayOf(clean)
                }
            }

            setOrRemove("TITLE", edited.title)
            setOrRemove("ARTIST", edited.artist)
            setOrRemove("ALBUM", edited.album)
            setOrRemove("ALBUMARTIST", edited.albumArtist, "ALBUM ARTIST")
            setOrRemove("DATE", edited.date, "YEAR")
            setOrRemove("GENRE", edited.genre)
            setOrRemove("TRACKNUMBER", edited.trackNumber, "TRACK")

            val textSaved = writeWithFd(context, song.uri) { fd ->
                TagLib.savePropertyMap(fd, updatedMap)
            }
            if (!textSaved) {
                return@withContext TagWriteResult.Error("TagLib could not write tags for this audio format")
            }

            if (newCoverJpegBytes != null && newCoverJpegBytes.isNotEmpty()) {
                val picture = Picture(
                    data = newCoverJpegBytes,
                    description = "Cover",
                    pictureType = "Front Cover",
                    mimeType = "image/jpeg"
                )
                val coverSaved = writeWithFd(context, song.uri) { fd ->
                    TagLib.savePictures(fd, arrayOf(picture))
                }
                if (!coverSaved) {
                    return@withContext TagWriteResult.Error("Tags saved, but could not embed cover art")
                }
            }

            rescanMediaStoreFile(context, song.uri)
            TagWriteResult.Success
        } catch (sec: SecurityException) {
            val sender = resolveWritePermissionSender(context, song.uri, sec)
            if (sender != null) {
                TagWriteResult.NeedsWritePermission(sender)
            } else {
                TagWriteResult.Error("Write permission denied by Android")
            }
        } catch (e: Exception) {
            TagWriteResult.Error(e.message ?: "Failed to save tags")
        }
    }

    private fun writeWithFd(context: Context, uri: Uri, action: (Int) -> Boolean): Boolean {
        val pfd = context.contentResolver.openFileDescriptor(uri, "rw")
            ?: throw SecurityException("Cannot open audio file for writing")
        return pfd.use {
            val dupFd = it.dup().detachFd()
            action(dupFd)
        }
    }

    private fun resolveWritePermissionSender(
        context: Context,
        uri: Uri,
        sec: SecurityException
    ): IntentSender? {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                runCatching {
                    MediaStore.createWriteRequest(context.contentResolver, listOf(uri)).intentSender
                }.getOrNull()
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException -> {
                sec.userAction.actionIntent.intentSender
            }
            else -> null
        }
    }

    private suspend fun rescanMediaStoreFile(context: Context, uri: Uri) {
        val filePath = runCatching {
            @Suppress("DEPRECATION")
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.Audio.Media.DATA),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
            }
        }.getOrNull()

        if (filePath != null) {
            withTimeoutOrNull(3000L) {
                suspendCancellableCoroutine<Unit> { cont ->
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(filePath),
                        null
                    ) { _, _ ->
                        if (cont.isActive) cont.resume(Unit)
                    }
                }
            }
        }
    }

    suspend fun downloadCoverBytes(urlString: String): ByteArray? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "NomaPlayer/1.0 (Android)")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { it.readBytes() }
            } else null
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Finds verified metadata for a freshly acquired file by trying providers in order:
     * Apple Music (iTunes) → Deezer → MusicBrainz. Returns the first verified match,
     * or null when none of them has the track.
     */
    suspend fun fetchAcquisitionEnrichment(
        title: String,
        artist: String,
        album: String,
        durationSec: Int
    ): EnrichedTrackMetadata? = withContext(Dispatchers.IO) {
        if (title.isBlank() || artist.isBlank()) return@withContext null
        val ctx = MatchContext(
            query = "$title $artist".trim(),
            hintTitle = title,
            hintArtist = artist,
            hintAlbum = album,
            hintDurationMs = if (durationSec > 0) durationSec * 1000L else 0L,
            isManualQuery = false
        )
        val attempts: List<() -> VerifiedProviderResult?> = listOf(
            { fetchAppleMusic(ctx) },
            { fetchDeezer(ctx) },
            { fetchMusicBrainz(ctx) }
        )
        for (attempt in attempts) {
            val result = try {
                attempt()
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            } ?: continue
            val cand = result.candidate
            val resolvedArtist = cand.artist.trim().ifBlank { artist }
            return@withContext EnrichedTrackMetadata(
                provider = result.provider,
                title = cand.title.trim().ifBlank { title },
                artist = resolvedArtist,
                album = cand.album?.trim().orEmpty().ifBlank { album },
                albumArtist = cand.albumArtist?.trim().orEmpty().ifBlank { resolvedArtist },
                releaseDate = cand.releaseDate?.trim()?.takeIf { it.isNotEmpty() },
                genre = cand.genres.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() },
                trackNumber = cand.trackNumber?.trim()?.takeIf { it.isNotEmpty() },
                coverUrl = cand.coverUrl?.trim()?.takeIf { it.isNotEmpty() }
            )
        }
        null
    }

    /**
     * Queries 5 keyless public metadata providers in parallel (Apple Music / iTunes,
     * Deezer, MusicBrainz + Cover Art Archive, TheAudioDB, LRCLIB).
     *
     * Each provider scores all returned candidates against title, artist, album, and exact
     * audio duration, rejecting wrong artists / covers / karaoke / compilations and returning
     * at most ONE verified match per provider.
     */
    suspend fun fetchAggregatedTagSuggestions(
        query: String,
        hintTitle: String = "",
        hintArtist: String = "",
        hintAlbum: String = "",
        hintDurationMs: Long = 0L,
        isManualQuery: Boolean = false
    ): AggregatedTagSuggestions = coroutineScope {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@coroutineScope AggregatedTagSuggestions()

        val cacheKey = "${trimmed.lowercase()}|${hintTitle.trim().lowercase()}|${hintArtist.trim().lowercase()}|${hintAlbum.trim().lowercase()}|${hintDurationMs / 1000L}|$isManualQuery"
        synchronized(suggestionCache) {
            suggestionCache[cacheKey]?.let { return@coroutineScope it }
        }

        val ctx = MatchContext(
            query = trimmed,
            hintTitle = hintTitle,
            hintArtist = hintArtist,
            hintAlbum = hintAlbum,
            hintDurationMs = hintDurationMs,
            isManualQuery = isManualQuery
        )

        val appleDef = async(Dispatchers.IO) { fetchAppleMusic(ctx) }
        val deezerDef = async(Dispatchers.IO) { fetchDeezer(ctx) }
        val mbDef = async(Dispatchers.IO) { fetchMusicBrainz(ctx) }
        val audioDbDef = async(Dispatchers.IO) { fetchTheAudioDb(ctx) }
        val lrcLibDef = async(Dispatchers.IO) { fetchLrcLib(ctx) }

        val verified = listOfNotNull(
            appleDef.await(),
            deezerDef.await(),
            mbDef.await(),
            audioDbDef.await(),
            lrcLibDef.await()
        ).sortedByDescending { it.candidate.score }

        fun mergeSingle(
            extractor: (ScoredCandidate) -> String?,
            maxItems: Int = 5
        ): List<TagSuggestion> {
            val map = LinkedHashMap<String, Triple<String, LinkedHashSet<String>, Int>>()
            verified.forEach { res ->
                val clean = extractor(res.candidate)?.trim().orEmpty()
                if (clean.isEmpty()) return@forEach
                val key = clean.lowercase()
                val existing = map[key]
                if (existing == null) {
                    map[key] = Triple(clean, linkedSetOf(res.provider), res.candidate.score)
                } else {
                    existing.second.add(res.provider)
                }
            }
            return map.values
                .sortedWith(compareByDescending<Triple<String, LinkedHashSet<String>, Int>> { it.second.size }.thenByDescending { it.third })
                .take(maxItems)
                .map { (value, providers, _) -> TagSuggestion(value, providers.toList()) }
        }

        fun mergeGenres(maxItems: Int = 10): List<TagSuggestion> {
            val map = LinkedHashMap<String, Triple<String, LinkedHashSet<String>, Int>>()
            verified.forEach { res ->
                res.candidate.genres.forEach { raw ->
                    val clean = raw.trim()
                    if (clean.isEmpty()) return@forEach
                    val key = clean.lowercase()
                    val existing = map[key]
                    if (existing == null) {
                        map[key] = Triple(clean, linkedSetOf(res.provider), res.candidate.score)
                    } else {
                        existing.second.add(res.provider)
                    }
                }
            }
            return map.values
                .sortedWith(compareByDescending<Triple<String, LinkedHashSet<String>, Int>> { it.second.size }.thenByDescending { it.third })
                .take(maxItems)
                .map { (value, providers, _) -> TagSuggestion(value, providers.toList()) }
        }

        fun mergeReleaseDates(): List<TagSuggestion> {
            // Group by exact normalized date; if a provider only gave YYYY and another gave YYYY-MM-DD
            // of the same year, fold the year-only provider into the full YYYY-MM-DD entry so we don't
            // show redundant "2018" next to "2018-04-20".
            data class DateBucket(
                val date: String,
                val providers: LinkedHashSet<String>,
                val albums: LinkedHashSet<String>,
                var bestScore: Int
            )

            val fullDates = LinkedHashMap<String, DateBucket>()
            val yearOnly = mutableListOf<Triple<String, String, Pair<String?, Int>>>()

            verified.forEach { res ->
                val rawDate = res.candidate.releaseDate?.trim().orEmpty()
                if (rawDate.isEmpty()) return@forEach
                val albumLabel = res.candidate.dateContext ?: res.candidate.album
                if (rawDate.length >= 10) {
                    val d = rawDate.take(10)
                    val bucket = fullDates.getOrPut(d) {
                        DateBucket(d, linkedSetOf(), linkedSetOf(), res.candidate.score)
                    }
                    bucket.providers.add(res.provider)
                    if (!albumLabel.isNullOrBlank()) bucket.albums.add(albumLabel)
                    if (res.candidate.score > bucket.bestScore) bucket.bestScore = res.candidate.score
                } else if (rawDate.length == 4 && rawDate.all { it.isDigit() }) {
                    yearOnly.add(Triple(rawDate, res.provider, albumLabel to res.candidate.score))
                }
            }

            // Attach year-only entries to matching full date if exact year exists, else add standalone
            yearOnly.forEach { (yr, provider, meta) ->
                val matchingFull = fullDates.values.filter { it.date.startsWith(yr) }
                if (matchingFull.isNotEmpty()) {
                    matchingFull.forEach { it.providers.add(provider) }
                } else {
                    val bucket = fullDates.getOrPut(yr) {
                        DateBucket(yr, linkedSetOf(), linkedSetOf(), meta.second)
                    }
                    bucket.providers.add(provider)
                    meta.first?.takeIf { it.isNotBlank() }?.let { bucket.albums.add(it) }
                }
            }

            // Sort by: consensus count desc -> earliest chronological date asc (original release beats reissue!)
            val sorted = fullDates.values.sortedWith(
                compareByDescending<DateBucket> { it.providers.size }
                    .thenBy { it.date }
                    .thenByDescending { it.bestScore }
            )

            val showAlbumNote = sorted.size > 1
            return sorted.take(5).map { b ->
                val note = if (showAlbumNote) {
                    b.albums.firstOrNull()?.take(24)
                } else null
                TagSuggestion(
                    value = b.date,
                    providers = b.providers.toList(),
                    contextNote = note
                )
            }
        }

        val seenCovers = HashSet<String>()
        val covers = buildList {
            verified.forEach { res ->
                val url = res.candidate.coverUrl
                if (!url.isNullOrBlank() && url.startsWith("http") && seenCovers.add(url)) {
                    add(CoverSuggestion(url = url, provider = res.provider))
                }
            }
        }

        val summaries = verified.map { res ->
            ProviderMatchSummary(
                provider = res.provider,
                matchedTitle = res.candidate.title,
                matchedArtist = res.candidate.artist,
                matchedAlbum = res.candidate.album,
                releaseDate = res.candidate.releaseDate,
                durationMs = res.candidate.durationMs,
                confidence = res.candidate.score.coerceIn(0, 100)
            )
        }

        val result = AggregatedTagSuggestions(
            titles = mergeSingle({ it.title }),
            artists = mergeSingle({ it.artist }),
            albums = mergeSingle({ it.album }),
            albumArtists = mergeSingle({ it.albumArtist }),
            releaseDates = mergeReleaseDates(),
            genres = mergeGenres(),
            trackNumbers = mergeSingle({ it.trackNumber }),
            covers = covers,
            matches = summaries
        )
        if (result.hasAnySuggestions) {
            synchronized(suggestionCache) {
                suggestionCache[cacheKey] = result
            }
        }
        result
    }

    // ── Candidate Verification & Confidence Scorer ────────────────────────────
    private fun scoreCandidate(
        ctx: MatchContext,
        candTitle: String,
        candArtist: String,
        candAlbum: String?,
        candAlbumArtist: String?,
        candDurationMs: Long?
    ): Int {
        if (candTitle.isBlank() || candArtist.isBlank()) return -1

        val combinedCandLower = "$candTitle $candArtist ${candAlbum.orEmpty()} ${candAlbumArtist.orEmpty()}".lowercase()
        val combinedLocalLower = "${ctx.query} ${ctx.validHintTitle} ${ctx.validHintArtist} ${ctx.validHintAlbum}".lowercase()

        // 1. Duration sanity check (hard reject wildly wrong track lengths like 1-min ringtones or 10-min medleys)
        var durationPts = 0
        val candDur = candDurationMs
        val hasDuration = ctx.hintDurationMs > 15_000L && candDur != null && candDur > 15_000L
        if (hasDuration) {
            val diffMs = abs(ctx.hintDurationMs - candDur)
            when {
                diffMs <= 2_500L -> durationPts = 24
                diffMs <= 5_500L -> durationPts = 17
                diffMs <= 10_000L -> durationPts = 10
                diffMs <= 20_000L -> durationPts = 2
                diffMs <= 40_000L -> durationPts = -16
                else -> return -1 // >40s off = different song / remix / extended edit
            }
        }

        var score = 0

        if (!ctx.isManualQuery && ctx.validHintTitle.isNotEmpty()) {
            val titleCrossScript = hasNonLatinScript(ctx.validHintTitle) != hasNonLatinScript(candTitle)
            val artistCrossScript = ctx.validHintArtist.isNotEmpty() &&
                (hasNonLatinScript(ctx.validHintArtist) != hasNonLatinScript(candArtist))

            val titleSim = stringSimilarity(ctx.validHintTitle, candTitle)
            val artistSim = if (ctx.validHintArtist.isNotEmpty()) {
                artistSimilarity(ctx.validHintArtist, candArtist)
            } else 0.7f

            // Hard reject wrong artists when same script!
            if (ctx.validHintArtist.isNotEmpty() && !artistCrossScript && artistSim < 0.35f) {
                return -1
            }
            // Hard reject wrong titles when same script!
            if (!titleCrossScript && titleSim < 0.45f) {
                return -1
            }
            // If BOTH title & artist are cross-script (e.g. local Japanese, remote English),
            // require a tight duration match so we don't accept random songs!
            if (titleCrossScript && artistCrossScript) {
                if (!hasDuration || abs(ctx.hintDurationMs - candDur) > 5_000L) {
                    return -1
                }
                score += 55 // Cross-script verified by exact duration
            } else {
                score += (titleSim * 42f).toInt()
                score += if (artistCrossScript && hasDuration && abs(ctx.hintDurationMs - candDur) <= 5_000L) {
                    24
                } else {
                    (artistSim * 34f).toInt()
                }
            }

            // Album bonus (helps lock onto the exact original album vs single vs compilation)
            if (ctx.validHintAlbum.isNotEmpty() && !candAlbum.isNullOrBlank()) {
                val albumSim = stringSimilarity(ctx.validHintAlbum, candAlbum)
                if (albumSim >= 0.85f) score += 14
                else if (albumSim >= 0.5f) score += 8
            }
        } else {
            // Manual search mode: match against the user's typed query words
            val candTokens = tokenize(normalizeCore("$candTitle $candArtist"))
            if (ctx.queryTokens.isEmpty() || candTokens.isEmpty()) return -1

            val matchedTokens = ctx.queryTokens.count { qTok ->
                candTokens.any { cTok -> cTok == qTok || (qTok.length >= 3 && (cTok.contains(qTok) || qTok.contains(cTok))) }
            }
            val coverage = matchedTokens.toFloat() / ctx.queryTokens.size.toFloat()
            if (coverage < 0.5f) return -1

            score += (coverage * 74f).toInt()
        }

        score += durationPts

        // 2. Anti-junk penalties (karaoke, tributes, sped-up, covers, etc.)
        if (JUNK_KEYWORDS.any { kw -> combinedCandLower.contains(kw) && !combinedLocalLower.contains(kw) }) {
            score -= 60
        }

        // 3. Variant mismatch penalties (live / remix / acoustic / demo when local isn't one)
        if (VARIANT_KEYWORDS.any { kw ->
                Regex("\\b${Regex.escape(kw)}\\b").containsMatchIn(combinedCandLower) &&
                    !Regex("\\b${Regex.escape(kw)}\\b").containsMatchIn(combinedLocalLower)
            }
        ) {
            score -= 22
        }

        // 4. Compilation album penalty so original studio albums & original release dates win
        val albumCheck = "${candAlbum.orEmpty()} ${candAlbumArtist.orEmpty()}".lowercase()
        if (COMPILATION_KEYWORDS.any { kw -> albumCheck.contains(kw) && !combinedLocalLower.contains(kw) }) {
            score -= 18
        }

        val minThreshold = if (ctx.isManualQuery) 48 else 54
        return if (score >= minThreshold) score else -1
    }

    private fun pickBestCandidate(candidates: List<ScoredCandidate>): ScoredCandidate? {
        if (candidates.isEmpty()) return null
        // Sort by highest confidence score; if two matches are nearly tied (within 5 pts),
        // prefer the earliest release date (original studio album over later reissue/deluxe!)
        val topScore = candidates.maxOf { it.score }
        val nearTop = candidates.filter { topScore - it.score <= 5 }
        return nearTop.minWithOrNull(
            compareBy<ScoredCandidate> { it.releaseDate?.take(10)?.ifBlank { "9999-99-99" } ?: "9999-99-99" }
                .thenByDescending { it.score }
        )
    }

    // ── Provider 1: Apple Music / iTunes Search API (0 API keys) ──────────────
    private fun fetchAppleMusic(ctx: MatchContext): VerifiedProviderResult? {
        val searchTerm = if (!ctx.isManualQuery && ctx.validHintTitle.isNotEmpty()) {
            "${stripTitleExtras(ctx.validHintTitle)} ${ctx.primaryHintArtist}".trim()
        } else {
            ctx.query
        }
        val encoded = URLEncoder.encode(searchTerm, "UTF-8")
        val json = httpGet("https://itunes.apple.com/search?term=$encoded&entity=song&limit=12&country=us")
            ?: return null

        return runCatching {
            val results = JSONObject(json).optJSONArray("results") ?: return@runCatching null
            val scored = mutableListOf<ScoredCandidate>()

            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val title = item.optString("trackName").trim()
                val artist = item.optString("artistName").trim()
                val album = item.optString("collectionName").trim().takeIf { it.isNotEmpty() }
                val albumArtist = item.optString("collectionArtistName").trim().takeIf { it.isNotEmpty() } ?: artist
                val durationMs = item.optLong("trackTimeMillis", 0L).takeIf { it > 0L }

                val score = scoreCandidate(
                    ctx = ctx,
                    candTitle = title,
                    candArtist = artist,
                    candAlbum = album,
                    candAlbumArtist = albumArtist,
                    candDurationMs = durationMs
                )
                if (score < 0) continue

                val date = item.optString("releaseDate").trim().take(10)
                    .takeIf { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
                val genre = item.optString("primaryGenreName").trim()
                    .takeIf { it.isNotEmpty() && !it.equals("Music", ignoreCase = true) }
                val tn = item.optInt("trackNumber", 0).takeIf { it > 0 }?.toString()
                val art100 = item.optString("artworkUrl100").trim()
                val coverUrl = if (art100.startsWith("http")) {
                    art100.replace("100x100bb", "1000x1000bb")
                } else null

                scored.add(
                    ScoredCandidate(
                        title = title,
                        artist = artist,
                        album = album,
                        albumArtist = albumArtist,
                        releaseDate = date,
                        genres = listOfNotNull(genre),
                        trackNumber = tn,
                        coverUrl = coverUrl,
                        durationMs = durationMs,
                        score = score
                    )
                )
            }

            val best = pickBestCandidate(scored) ?: return@runCatching null
            VerifiedProviderResult(provider = "Apple Music", candidate = best)
        }.getOrNull()
    }

    // ── Provider 2: Deezer Public API (0 API keys) ────────────────────────────
    private fun fetchDeezer(ctx: MatchContext): VerifiedProviderResult? {
        val strictQuery = if (!ctx.isManualQuery && ctx.validHintTitle.isNotEmpty() && ctx.primaryHintArtist.isNotEmpty()) {
            "artist:\"${ctx.primaryHintArtist}\" track:\"${stripTitleExtras(ctx.validHintTitle)}\""
        } else null

        val rawJson = strictQuery?.let { q ->
            httpGet("https://api.deezer.com/search?q=${URLEncoder.encode(q, "UTF-8")}&limit=10")
                ?.takeIf { (JSONObject(it).optJSONArray("data")?.length() ?: 0) > 0 }
        } ?: httpGet("https://api.deezer.com/search?q=${URLEncoder.encode(ctx.query, "UTF-8")}&limit=12")
            ?: return null

        return runCatching {
            val data = JSONObject(rawJson).optJSONArray("data") ?: return@runCatching null
            val scored = mutableListOf<ScoredCandidate>()

            for (i in 0 until data.length()) {
                val track = data.optJSONObject(i) ?: continue
                val trackId = track.optLong("id", 0L)
                val title = track.optString("title").trim()
                val artist = track.optJSONObject("artist")?.optString("name")?.trim().orEmpty()
                val albumObj = track.optJSONObject("album")
                val albumId = albumObj?.optLong("id", 0L) ?: 0L
                val albumTitle = albumObj?.optString("title")?.trim()?.takeIf { it.isNotEmpty() }
                val durationSec = track.optLong("duration", 0L)
                val durationMs = if (durationSec > 0L) durationSec * 1000L else null

                val score = scoreCandidate(
                    ctx = ctx,
                    candTitle = title,
                    candArtist = artist,
                    candAlbum = albumTitle,
                    candAlbumArtist = null,
                    candDurationMs = durationMs
                )
                if (score < 0) continue

                val coverUrl = albumObj?.optString("cover_xl")?.takeIf { it.startsWith("http") }
                    ?: albumObj?.optString("cover_big")?.takeIf { it.startsWith("http") }
                    ?: albumObj?.optString("cover_medium")?.takeIf { it.startsWith("http") }

                scored.add(
                    ScoredCandidate(
                        title = title,
                        artist = artist,
                        album = albumTitle,
                        albumArtist = artist,
                        releaseDate = null,
                        genres = emptyList(),
                        trackNumber = null,
                        coverUrl = coverUrl,
                        durationMs = durationMs,
                        score = score,
                        rawId = trackId,
                        rawSecondaryId = albumId
                    )
                )
            }

            val winner = pickBestCandidate(scored) ?: return@runCatching null

            // Fetch full album record ONLY for the 1 verified winning track
            var releaseDate: String? = null
            var albumArtist: String? = winner.albumArtist
            var trackNum: String? = null
            val genres = mutableListOf<String>()

            if (winner.rawSecondaryId > 0L) {
                val albumJson = httpGet("https://api.deezer.com/album/${winner.rawSecondaryId}")
                if (albumJson != null) {
                    runCatching {
                        val a = JSONObject(albumJson)
                        releaseDate = a.optString("release_date").trim()
                            .takeIf { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && !it.startsWith("0000") }
                        a.optJSONObject("artist")?.optString("name")?.trim()
                            ?.takeIf { it.isNotEmpty() }
                            ?.let { albumArtist = it }
                        val genresArr = a.optJSONObject("genres")?.optJSONArray("data")
                        if (genresArr != null) {
                            for (gIdx in 0 until genresArr.length()) {
                                genresArr.optJSONObject(gIdx)?.optString("name")?.trim()
                                    ?.takeIf { it.isNotEmpty() }
                                    ?.let { genres.add(it) }
                            }
                        }
                        val tracksArr = a.optJSONObject("tracks")?.optJSONArray("data")
                        if (tracksArr != null) {
                            for (tIdx in 0 until tracksArr.length()) {
                                val tObj = tracksArr.optJSONObject(tIdx)
                                if (tObj?.optLong("id") == winner.rawId ||
                                    tObj?.optString("title").equals(winner.title, ignoreCase = true)
                                ) {
                                    trackNum = (tIdx + 1).toString()
                                    break
                                }
                            }
                        }
                    }
                }
            }

            VerifiedProviderResult(
                provider = "Deezer",
                candidate = winner.copy(
                    albumArtist = albumArtist,
                    releaseDate = releaseDate,
                    genres = genres,
                    trackNumber = trackNum
                )
            )
        }.getOrNull()
    }

    // ── Provider 3: MusicBrainz + Cover Art Archive (0 API keys) ──────────────
    private fun fetchMusicBrainz(ctx: MatchContext): VerifiedProviderResult? {
        val structured = if (!ctx.isManualQuery && ctx.validHintTitle.isNotEmpty() && ctx.primaryHintArtist.isNotEmpty()) {
            "recording:\"${escapeLucene(stripTitleExtras(ctx.validHintTitle))}\" AND artist:\"${escapeLucene(ctx.primaryHintArtist)}\""
        } else null

        val rawJson = structured?.let { q ->
            httpGet("https://musicbrainz.org/ws/2/recording/?query=${URLEncoder.encode(q, "UTF-8")}&limit=8&fmt=json")
                ?.takeIf { (JSONObject(it).optJSONArray("recordings")?.length() ?: 0) > 0 }
        } ?: httpGet("https://musicbrainz.org/ws/2/recording/?query=${URLEncoder.encode(ctx.query, "UTF-8")}&limit=8&fmt=json")
            ?: return null

        return runCatching {
            val recordings = JSONObject(rawJson).optJSONArray("recordings") ?: return@runCatching null
            val scored = mutableListOf<ScoredCandidate>()

            for (i in 0 until recordings.length()) {
                val rec = recordings.optJSONObject(i) ?: continue
                val title = rec.optString("title").trim()
                val durationMs = rec.optLong("length", 0L).takeIf { it > 0L }

                val credits = rec.optJSONArray("artist-credit")
                val artistNames = buildList {
                    if (credits != null) {
                        for (c in 0 until credits.length()) {
                            val item = credits.optJSONObject(c)
                            val name = item?.optString("name")?.trim()?.takeIf { it.isNotEmpty() }
                                ?: item?.optJSONObject("artist")?.optString("name")?.trim()
                                ?: ""
                            if (name.isNotEmpty()) add(name)
                        }
                    }
                }
                val artist = artistNames.joinToString(", ")
                val albumArtist = artistNames.firstOrNull()

                // Pick the single best release (preferring matching album or official non-compilation studio release)
                val bestRelease = pickBestMusicBrainzRelease(rec.optJSONArray("releases"), ctx.validHintAlbum)
                val albumTitle = bestRelease?.optString("title")?.trim()?.takeIf { it.isNotEmpty() }

                val score = scoreCandidate(
                    ctx = ctx,
                    candTitle = title,
                    candArtist = artist,
                    candAlbum = albumTitle,
                    candAlbumArtist = albumArtist,
                    candDurationMs = durationMs
                )
                if (score < 0) continue

                // Prefer first-release-date (true original release date computed by MusicBrainz!)
                val firstRelDate = rec.optString("first-release-date").trim()
                    .takeIf { it.matches(Regex("\\d{4}(-\\d{2}(-\\d{2})?)?")) }
                val bestRelDate = bestRelease?.optString("date")?.trim()
                    ?.takeIf { it.matches(Regex("\\d{4}(-\\d{2}(-\\d{2})?)?")) }
                val chosenDate = when {
                    firstRelDate != null && bestRelDate != null -> {
                        // Prefer full YYYY-MM-DD of earliest year
                        if (bestRelDate.take(4) == firstRelDate.take(4) && bestRelDate.length > firstRelDate.length) {
                            bestRelDate
                        } else if (firstRelDate <= bestRelDate) firstRelDate else bestRelDate
                    }
                    else -> firstRelDate ?: bestRelDate
                }

                // Filter genuine genre tags sorted by community vote count
                val genreTags = mutableListOf<Pair<String, Int>>()
                val tags = rec.optJSONArray("tags")
                if (tags != null) {
                    for (t in 0 until tags.length()) {
                        val tagObj = tags.optJSONObject(t) ?: continue
                        val rawTag = tagObj.optString("name").trim()
                        val count = tagObj.optInt("count", 0)
                        val lower = rawTag.lowercase()
                        if (rawTag.length in 2..26 &&
                            lower !in NON_GENRE_MB_TAGS &&
                            !lower.matches(Regex("\\d{4}s?")) &&
                            count >= 0
                        ) {
                            genreTags.add(formatGenreCase(rawTag) to count)
                        }
                    }
                }
                val cleanGenres = genreTags
                    .sortedByDescending { it.second }
                    .map { it.first }
                    .distinct()
                    .take(4)

                val trackNum = bestRelease?.optJSONArray("media")
                    ?.optJSONObject(0)
                    ?.optJSONArray("track")
                    ?.optJSONObject(0)
                    ?.optString("number")?.trim()
                    ?.filter { it.isDigit() }
                    ?.takeIf { it.isNotEmpty() }

                val relId = bestRelease?.optString("id")?.trim().orEmpty()
                val coverUrl = if (relId.isNotEmpty()) {
                    listOf(
                        "https://coverartarchive.org/release/$relId/front-1200",
                        "https://coverartarchive.org/release/$relId/front-500"
                    ).firstOrNull { urlExists(it) }
                } else null

                scored.add(
                    ScoredCandidate(
                        title = title,
                        artist = artist,
                        album = albumTitle,
                        albumArtist = albumArtist,
                        releaseDate = chosenDate,
                        genres = cleanGenres,
                        trackNumber = trackNum,
                        coverUrl = coverUrl,
                        durationMs = durationMs,
                        score = score,
                        dateContext = if (chosenDate == firstRelDate) "Original" else albumTitle
                    )
                )
            }

            val winner = pickBestCandidate(scored) ?: return@runCatching null
            VerifiedProviderResult(provider = "MusicBrainz", candidate = winner)
        }.getOrNull()
    }

    private fun pickBestMusicBrainzRelease(releases: JSONArray?, hintAlbum: String): JSONObject? {
        if (releases == null || releases.length() == 0) return null
        var best: JSONObject? = null
        var bestRank = Int.MIN_VALUE

        for (r in 0 until releases.length()) {
            val rel = releases.optJSONObject(r) ?: continue
            var rank = 0
            val status = rel.optString("status")
            if (status.equals("Official", ignoreCase = true)) rank += 25
            else if (status.equals("Bootleg", ignoreCase = true)) rank -= 40

            val rg = rel.optJSONObject("release-group")
            val primaryType = rg?.optString("primary-type").orEmpty()
            when {
                primaryType.equals("Album", ignoreCase = true) -> rank += 20
                primaryType.equals("EP", ignoreCase = true) -> rank += 14
                primaryType.equals("Single", ignoreCase = true) -> rank += 12
            }

            val secondary = rg?.optJSONArray("secondary-types")
            if (secondary != null) {
                for (s in 0 until secondary.length()) {
                    val st = secondary.optString(s)
                    if (st.equals("Compilation", ignoreCase = true) ||
                        st.equals("DJ-mix", ignoreCase = true) ||
                        st.equals("Mixtape/Street", ignoreCase = true)
                    ) {
                        rank -= 30
                    }
                    if (st.equals("Live", ignoreCase = true) || st.equals("Remix", ignoreCase = true)) {
                        rank -= 15
                    }
                }
            }

            val relTitle = rel.optString("title").trim()
            if (hintAlbum.isNotEmpty() && relTitle.isNotEmpty()) {
                val sim = stringSimilarity(hintAlbum, relTitle)
                if (sim >= 0.8f) rank += 35
                else if (sim >= 0.5f) rank += 15
            }

            // Slight preference for releases that have a valid date
            val relDate = rel.optString("date").trim()
            if (relDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) rank += 8
            else if (relDate.matches(Regex("\\d{4}"))) rank += 4

            if (rank > bestRank) {
                bestRank = rank
                best = rel
            }
        }
        return best
    }

    // ── Provider 4: TheAudioDB (Public keyless tier "123") ────────────────────
    private fun fetchTheAudioDb(ctx: MatchContext): VerifiedProviderResult? {
        val (artistQuery, titleQuery) = if (!ctx.isManualQuery && ctx.primaryHintArtist.isNotEmpty() && ctx.validHintTitle.isNotEmpty()) {
            ctx.primaryHintArtist to stripTitleExtras(ctx.validHintTitle)
        } else if (ctx.query.contains(" - ")) {
            val parts = ctx.query.split(" - ", limit = 2)
            parts[0].trim() to parts[1].trim()
        } else if (ctx.primaryHintArtist.isNotEmpty()) {
            ctx.primaryHintArtist to ctx.query
        } else {
            return null
        }

        if (artistQuery.isEmpty() || titleQuery.isEmpty()) return null

        val s = URLEncoder.encode(artistQuery, "UTF-8")
        val t = URLEncoder.encode(titleQuery, "UTF-8")
        val json = httpGet("https://www.theaudiodb.com/api/v1/json/123/searchtrack.php?s=$s&t=$t")
            ?: return null

        return runCatching {
            val trackArr = JSONObject(json).optJSONArray("track") ?: return@runCatching null
            val scored = mutableListOf<ScoredCandidate>()

            for (i in 0 until trackArr.length()) {
                val obj = trackArr.optJSONObject(i) ?: continue
                val title = obj.optString("strTrack").trim().takeIf { it.isNotEmpty() && it != "null" } ?: continue
                val artist = obj.optString("strArtist").trim().takeIf { it.isNotEmpty() && it != "null" } ?: continue
                val album = obj.optString("strAlbum").trim().takeIf { it.isNotEmpty() && it != "null" }
                val durationMs = obj.optString("intDuration").trim().toLongOrNull()?.takeIf { it > 0L }

                val score = scoreCandidate(
                    ctx = ctx,
                    candTitle = title,
                    candArtist = artist,
                    candAlbum = album,
                    candAlbumArtist = artist,
                    candDurationMs = durationMs
                )
                if (score < 0) continue

                val genres = buildList {
                    obj.optString("strGenre").trim().takeIf { it.isNotEmpty() && it != "null" }?.let { add(it) }
                    obj.optString("strStyle").trim().takeIf { it.isNotEmpty() && it != "null" }?.let { add(it) }
                }.distinct()

                val tn = obj.optString("intTrackNumber").trim().filter { it.isDigit() }
                    .takeIf { it.isNotEmpty() && it != "0" }
                val thumb = obj.optString("strTrackThumb").trim().takeIf { it.startsWith("http") }
                val idAlbum = obj.optString("idAlbum").trim().toLongOrNull() ?: 0L

                scored.add(
                    ScoredCandidate(
                        title = title,
                        artist = artist,
                        album = album,
                        albumArtist = artist,
                        releaseDate = null,
                        genres = genres,
                        trackNumber = tn,
                        coverUrl = thumb,
                        durationMs = durationMs,
                        score = score,
                        rawSecondaryId = idAlbum
                    )
                )
            }

            val winner = pickBestCandidate(scored) ?: return@runCatching null

            // Enrich with release year & high-res album art from album.php if album ID is present
            var releaseDate: String? = null
            var coverUrl: String? = winner.coverUrl
            if (winner.rawSecondaryId > 0L) {
                val albumJson = httpGet("https://www.theaudiodb.com/api/v1/json/123/album.php?m=${winner.rawSecondaryId}")
                if (albumJson != null) {
                    runCatching {
                        val alb = JSONObject(albumJson).optJSONArray("album")?.optJSONObject(0)
                        if (alb != null) {
                            releaseDate = alb.optString("intYearReleased").trim()
                                .takeIf { it.matches(Regex("\\d{4}")) && it != "0000" }
                            if (coverUrl == null) {
                                coverUrl = alb.optString("strAlbumThumb").trim().takeIf { it.startsWith("http") }
                            }
                        }
                    }
                }
            }

            VerifiedProviderResult(
                provider = "TheAudioDB",
                candidate = winner.copy(releaseDate = releaseDate, coverUrl = coverUrl)
            )
        }.getOrNull()
    }

    // ── Provider 5: LRCLIB Public API (0 API keys) ────────────────────────────
    private fun fetchLrcLib(ctx: MatchContext): VerifiedProviderResult? {
        val url = if (!ctx.isManualQuery && ctx.validHintTitle.isNotEmpty() && ctx.primaryHintArtist.isNotEmpty()) {
            val t = URLEncoder.encode(stripTitleExtras(ctx.validHintTitle), "UTF-8")
            val a = URLEncoder.encode(ctx.primaryHintArtist, "UTF-8")
            "https://lrclib.net/api/search?track_name=$t&artist_name=$a"
        } else {
            "https://lrclib.net/api/search?q=${URLEncoder.encode(ctx.query, "UTF-8")}"
        }

        val json = httpGet(url) ?: return null
        return runCatching {
            val arr = JSONArray(json)
            val scored = mutableListOf<ScoredCandidate>()

            for (i in 0 until arr.length().coerceAtMost(10)) {
                val obj = arr.optJSONObject(i) ?: continue
                val title = obj.optString("trackName").trim()
                val artist = obj.optString("artistName").trim()
                val album = obj.optString("albumName").trim().takeIf { it.isNotEmpty() }
                val durSec = obj.optDouble("duration", 0.0)
                val durationMs = if (durSec > 1.0) (durSec * 1000.0).toLong() else null

                val score = scoreCandidate(
                    ctx = ctx,
                    candTitle = title,
                    candArtist = artist,
                    candAlbum = album,
                    candAlbumArtist = null,
                    candDurationMs = durationMs
                )
                if (score < 0) continue

                scored.add(
                    ScoredCandidate(
                        title = title,
                        artist = artist,
                        album = album,
                        albumArtist = null,
                        releaseDate = null,
                        genres = emptyList(),
                        trackNumber = null,
                        coverUrl = null,
                        durationMs = durationMs,
                        score = score
                    )
                )
            }

            val winner = pickBestCandidate(scored) ?: return@runCatching null
            VerifiedProviderResult(provider = "LRCLIB", candidate = winner)
        }.getOrNull()
    }

    // ── String Similarity & Normalization Helpers ─────────────────────────────
    private fun isPlaceholderTag(text: String): Boolean {
        val l = text.trim().lowercase()
        return l.isEmpty() || l == "unknown" || l == "<unknown>" ||
            l == "unknown artist" || l == "unknown album" || l == "various artists"
    }

    private fun stripTitleExtras(title: String): String {
        return title
            .replace(TITLE_PAREN_EXTRAS_REGEX, "")
            .replace(TITLE_DASH_EXTRAS_REGEX, "")
            .trim()
            .ifEmpty { title.trim() }
    }

    private fun extractPrimaryArtist(artist: String): String {
        if (artist.isBlank()) return ""
        return artist
            .split(PRIMARY_ARTIST_SPLIT_REGEX)
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?: artist.trim()
    }

    private fun normalizeCore(text: String): String {
        val stripped = stripTitleExtras(text)
        val nfd = Normalizer.normalize(stripped, Normalizer.Form.NFD)
        val noAccents = nfd.replace(DIACRITICS_REGEX, "")
        return noAccents
            .lowercase()
            .replace("&", " and ")
            .replace(NON_WORD_SPACE_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    private fun tokenize(normalized: String): Set<String> {
        if (normalized.isEmpty()) return emptySet()
        return normalized.split(' ').filter { it.isNotEmpty() }.toSet()
    }

    private fun stringSimilarity(a: String, b: String): Float {
        val na = normalizeCore(a)
        val nb = normalizeCore(b)
        if (na.isEmpty() || nb.isEmpty()) return 0f
        if (na == nb) return 1.0f
        if (na.contains(nb) || nb.contains(na)) {
            val ratio = minOf(na.length, nb.length).toFloat() / maxOf(na.length, nb.length).toFloat()
            return 0.72f + (ratio * 0.25f)
        }
        val ta = tokenize(na)
        val tb = tokenize(nb)
        if (ta.isEmpty() || tb.isEmpty()) return 0f
        val intersection = ta.intersect(tb).size
        if (intersection == 0) return 0f
        // F1 token overlap
        return (2f * intersection) / (ta.size + tb.size).toFloat()
    }

    private fun artistSimilarity(localArtist: String, candArtist: String): Float {
        val fullSim = stringSimilarity(localArtist, candArtist)
        val localPrimary = extractPrimaryArtist(localArtist)
        val candPrimary = extractPrimaryArtist(candArtist)
        val primarySim = stringSimilarity(localPrimary, candPrimary)

        // Also check if primary artist of one appears inside multi-artist list of the other
        val localParts = localArtist.split(ALL_ARTIST_SPLIT_REGEX)
            .map { normalizeCore(it) }.filter { it.isNotEmpty() }
        val candParts = candArtist.split(ALL_ARTIST_SPLIT_REGEX)
            .map { normalizeCore(it) }.filter { it.isNotEmpty() }

        val partBest = if (localParts.any { lp -> candParts.any { cp -> lp == cp } }) 0.92f else 0f
        return maxOf(fullSim, primarySim, partBest)
    }

    private fun escapeLucene(value: String): String {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
    }

    private fun formatGenreCase(raw: String): String {
        return raw.split(MULTI_SPACE_REGEX).joinToString(" ") { word ->
            when (word.lowercase()) {
                "r&b", "rnb" -> "R&B"
                "edm" -> "EDM"
                "k-pop" -> "K-Pop"
                "j-pop" -> "J-Pop"
                "j-rock" -> "J-Rock"
                "lo-fi", "lofi" -> "Lo-Fi"
                "hip-hop" -> "Hip-Hop"
                else -> word.replaceFirstChar { it.uppercase() }
            }
        }
    }

    private fun urlExists(urlString: String): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 3500
                readTimeout = 3500
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "NomaPlayer/1.0 (https://github.com/noma)")
            }
            val ok = conn.responseCode in 200..299
            if (!ok) conn.errorStream?.close()
            ok
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun httpGet(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "NomaPlayer/1.0 (https://github.com/noma)")
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                conn.errorStream?.close()
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
