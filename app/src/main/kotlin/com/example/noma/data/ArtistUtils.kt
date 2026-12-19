package com.example.noma.data

private val ArtistSplitRegex = Regex("""(?i)(?:\s*[\(\[]\s*(?:feat\.?|ft\.?|featuring)\s+|\s+(?:feat\.?|ft\.?|featuring|x)\s+|[,;/]|\s*[\)\]]\s*)""")
private val FeatureSplitRegex = Regex("""(?i)(?:\s*[\(\[]\s*|\s+)(?:feat\.?|ft\.?|featuring)\s+""")
private val TitleFeatureClauseRegex = Regex(
    """(?i)\s*(?:\(\s*(?:feat\.?|ft\.?|featuring)\s+[^()]*\)|\[\s*(?:feat\.?|ft\.?|featuring)\s+[^\[\]]*\])"""
)
private val MultiSpaceRegex = Regex("""\s{2,}""")
private val FourDigitYearRegex = Regex("""\b(19\d{2}|20\d{2})\b""")

/**
 * Removes parenthesized/bracketed featured-artist clauses (e.g. "(feat. Artist B)",
 * "[ft. Artist B]", "(featuring Artist B)") from a track title while preserving
 * non-feature parentheticals like "(Remix)", "(Live)", or "(2024 Remaster)".
 * Falls back to the trimmed original string if stripping would leave it blank.
 */
fun stripFeaturedFromTitle(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val cleaned = MultiSpaceRegex
        .replace(TitleFeatureClauseRegex.replace(trimmed, ""), " ")
        .trim()
    return cleaned.ifEmpty { trimmed }
}

/**
 * Splits a multi-artist credit string (e.g. "Jay, Jaz", "Jay feat. Jaz", "Jay x Jaz")
 * into individual artist names while keeping "&" intact for duo/band names.
 */
fun splitArtistNames(raw: String): List<String> {
    val clean = raw.trim()
    if (clean.isEmpty()) return listOf("Unknown Artist")
    val seen = HashSet<String>()
    return ArtistSplitRegex.split(clean)
        .map { it.trim() }
        .filter { it.isNotEmpty() && seen.add(it.lowercase()) }
        .ifEmpty { listOf("Unknown Artist") }
}

/**
 * Returns the lead/primary artist credit(s) before any "feat./ft./featuring" clause.
 */
fun primaryArtistNames(raw: String): List<String> {
    val leadPart = FeatureSplitRegex.split(raw.trim()).firstOrNull()?.trim().orEmpty()
    return splitArtistNames(leadPart)
}

/**
 * Returns true if [artistName] appears anywhere in [song]'s artist credit.
 */
fun songCreditsArtist(song: Song, artistName: String): Boolean {
    return splitArtistNames(song.artist).any { it.equals(artistName, ignoreCase = true) }
}

/**
 * Determines whether an album (represented by ALL songs in that album in the user's library)
 * is created by [artistName], versus an album where [artistName] only appears as a feature/guest.
 */
fun isAlbumCreatedByArtist(albumSongs: List<Song>, artistName: String): Boolean {
    if (albumSongs.isEmpty()) return false
    val target = artistName.trim()

    // 1. Prefer explicit ALBUM_ARTIST metadata when available and not "Various Artists"
    val explicitAlbumArtists = albumSongs
        .mapNotNull { it.albumArtist?.trim()?.takeIf { a -> a.isNotEmpty() } }
        .filterNot { it.equals("Various Artists", ignoreCase = true) || it.equals("VA", ignoreCase = true) }

    if (explicitAlbumArtists.isNotEmpty()) {
        val matchesAlbumArtist = explicitAlbumArtists.any { raw ->
            splitArtistNames(raw).any { it.equals(target, ignoreCase = true) }
        }
        return matchesAlbumArtist
    }

    // 2. Fallback heuristic: check if the artist is a lead/primary artist (not after "feat.")
    //    on at least half of the album's tracks.
    val leadTrackCount = albumSongs.count { song ->
        val raw = song.artist.trim()
        val hasExplicitFeat = FeatureSplitRegex.containsMatchIn(raw)
        if (hasExplicitFeat) {
            primaryArtistNames(raw).any { it.equals(target, ignoreCase = true) }
        } else {
            val parts = splitArtistNames(raw)
            // On a multi-track album, being first-listed counts as lead; on a 1-track single,
            // any co-credited artist (without "feat.") counts as co-creator.
            if (albumSongs.size == 1) {
                parts.any { it.equals(target, ignoreCase = true) }
            } else {
                parts.firstOrNull()?.equals(target, ignoreCase = true) == true
            }
        }
    }

    return leadTrackCount * 2 >= albumSongs.size && leadTrackCount > 0
}

/**
 * Extracts all guest/featured artists across [albumSongs], excluding [albumCreatorNames].
 */
fun extractFeaturedArtists(albumSongs: List<Song>, mainArtistName: String): List<String> {
    val excluded = HashSet<String>().apply {
        add(mainArtistName.trim().lowercase())
        albumSongs.mapNotNull { it.albumArtist?.trim()?.takeIf { a -> a.isNotEmpty() } }
            .filterNot { it.equals("Various Artists", ignoreCase = true) }
            .forEach { raw ->
                splitArtistNames(raw).forEach { add(it.lowercase()) }
            }
    }

    val seen = HashSet<String>()
    val result = mutableListOf<String>()
    albumSongs.forEach { song ->
        splitArtistNames(song.artist).forEach { name ->
            val key = name.lowercase()
            if (key !in excluded && key != "unknown artist" && seen.add(key)) {
                result.add(name)
            }
        }
    }
    return result
}

/**
 * Extracts a 4-digit release year from formatted date strings such as `"Mar 23, 2004"`,
 * `"2026-05-01"`, or `"1999"`, falling back to [fallbackYear] when valid.
 */
fun extractReleaseYear(dateText: String?, fallbackYear: Int? = null): String? {
    if (!dateText.isNullOrBlank()) {
        FourDigitYearRegex.find(dateText)?.value?.let { return it }
    }
    return fallbackYear?.takeIf { it in 1900..2100 }?.toString()
}

/**
 * Resolves the display artist name for a local album without mislabeling single-artist albums
 * that contain guest/featured collaborations as `"Various Artists"`.
 */
fun resolveAlbumArtistName(
    artistCredits: List<String>,
    albumArtists: List<String?> = emptyList()
): String {
    if (artistCredits.isEmpty()) return "Unknown Artist"

    // 1. Prefer explicit non-VA albumArtist metadata when consistent
    val cleanAlbumArtists = albumArtists
        .mapNotNull { it?.trim()?.takeIf { a -> a.isNotEmpty() && !a.equals("<unknown>", ignoreCase = true) } }
    val nonVaAlbumArtists = cleanAlbumArtists.filterNot {
        it.equals("Various Artists", ignoreCase = true) || it.equals("VA", ignoreCase = true)
    }
    if (nonVaAlbumArtists.isNotEmpty()) {
        val grouped = nonVaAlbumArtists.groupingBy { it.lowercase() }.eachCount()
        val topKey = grouped.maxByOrNull { it.value }?.key
        if (topKey != null && grouped[topKey]!! * 2 >= nonVaAlbumArtists.size) {
            return nonVaAlbumArtists.first { it.equals(topKey, ignoreCase = true) }
        }
    }

    // 2. Single distinct track artist string
    val cleanArtists = artistCredits
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true) }
    val distinctArtists = cleanArtists.distinctBy { it.lowercase() }
    if (distinctArtists.isEmpty()) return "Unknown Artist"
    if (distinctArtists.size == 1) return distinctArtists.first()

    // 3. Check for a dominant primary artist across tracks (handles featured/collab tracks like "Billie Eilish, Vince Staples")
    val primaryCounts = LinkedHashMap<String, Int>()
    val canonicalNames = HashMap<String, String>()
    cleanArtists.forEach { raw ->
        val seenInTrack = HashSet<String>()
        primaryArtistNames(raw).forEach { name ->
            val key = name.lowercase()
            if (key != "unknown artist" && seenInTrack.add(key)) {
                primaryCounts[key] = (primaryCounts[key] ?: 0) + 1
                canonicalNames.putIfAbsent(key, name)
            }
        }
    }
    val topPrimary = primaryCounts.maxByOrNull { it.value }
    if (topPrimary != null) {
        val count = topPrimary.value
        val total = cleanArtists.size
        val isDominant = if (total == 2) count == 2 else count * 2 > total
        if (isDominant) {
            return canonicalNames[topPrimary.key] ?: "Various Artists"
        }
    }

    return "Various Artists"
}

fun resolveAlbumArtistName(albumSongs: List<Song>): String {
    return resolveAlbumArtistName(
        artistCredits = albumSongs.map { it.artist },
        albumArtists = albumSongs.map { it.albumArtist }
    )
}
