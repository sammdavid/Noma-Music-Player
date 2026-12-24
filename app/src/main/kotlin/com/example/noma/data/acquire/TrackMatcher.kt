package com.example.noma.data.acquire

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Compares candidate audio-source metadata against the selected Deezer track.
 *
 * Pure Kotlin (no Android imports) so it is covered by JVM unit tests.
 * This is a heuristic: a high score means "metadata lines up", never that the audio is identical.
 */
object TrackMatcher {

    // Initial heuristic weights (title 35 / artist 30 / duration 25 / album+version 10).
    const val WEIGHT_TITLE = 0.35f
    const val WEIGHT_ARTIST = 0.30f
    const val WEIGHT_DURATION = 0.25f
    const val WEIGHT_ALBUM = 0.10f

    /** Multiplier applied when a suspicious recording variant (live/remix/cover/...) is detected. */
    const val VERSION_PENALTY = 0.55f

    const val HIGH_THRESHOLD = 0.82f
    const val MEDIUM_THRESHOLD = 0.62f

    private const val UNKNOWN_DURATION_SCORE = 0.5f
    private const val NEUTRAL_ALBUM_SCORE = 0.6f
    private const val ALBUM_MATCH_SCORE = 1.0f
    private const val ALBUM_FLAGGED_SCORE = 0.2f
    private const val DURATION_GRACE_SEC = 2
    private const val DURATION_WARN_DELTA_SEC = 12

    private val DIACRITICS = Regex("\\p{M}+")
    private val NON_ALNUM = Regex("[^a-z0-9]+")
    // ICU regex (Android) rejects an unescaped `]` after `^` in a negated class, unlike desktop Java.
    /** Removes (...) / [...] / {...} groups with a plain scan (Android's ICU regex rejects some negated classes). */
    internal fun stripBracketed(input: String): String {
        val out = StringBuilder(input.length)
        var depth = 0
        for (ch in input) {
            when (ch) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (depth > 0) depth-- else out.append(ch)
                else -> if (depth == 0) out.append(ch)
            }
        }
        return out.toString()
    }

    /** Noise tokens that appear in uploader titles but carry no identity information. */
    private val TITLE_NOISE = setOf(
        "official", "video", "audio", "lyric", "lyrics", "visualizer", "visualiser",
        "hd", "hq", "4k", "8k", "mv", "m", "v", "topic", "music", "song", "full",
        "remaster", "remastered", "explicit", "clean", "clip", "version", "audio",
        "with", "and", "the", "a", "an", "of", "feat", "ft", "featuring", "prod",
        "by", "on", "at", "in", "to", "from"
    )

    private val UPLOADER_SUFFIXES = listOf(" topic", " vevo", " official", " tv", " records", " music")

    private const val TOPIC_SUFFIX = " - topic"

    private val FLAG_PATTERNS: List<Pair<MatchFlag, Regex>> = listOf(
        MatchFlag.LIVE to Regex("\\b(live|concert|unplugged|in concert|en vivo|en directo)\\b"),
        MatchFlag.REMIX to Regex("\\b(remix|rmx|bootleg|rework|flip|mashup|mash-up|dj .* mix)\\b"),
        MatchFlag.COVER to Regex("\\b(cover|covered by|tribute|karaoke version of|parody)\\b"),
        MatchFlag.INSTRUMENTAL to Regex("\\b(instrumental|inst\\.?|no vocals|minus one|off vocal|backing track)\\b"),
        MatchFlag.KARAOKE to Regex("\\b(karaoke|sing along|sing-along)\\b"),
        MatchFlag.SPED_UP to Regex("\\b(sped up|speed up|nightcore|pitched up|chipmunk)\\b"),
        MatchFlag.SLOWED to Regex("\\b(slowed|reverb|slowed \\+ reverb|slowed and reverb|daycore)\\b"),
        MatchFlag.EXTENDED to Regex("\\b(extended|long version|full length|full album version|10 hours?|1 hour)\\b"),
        MatchFlag.ACOUSTIC to Regex("\\b(acoustic|piano version|stripped|piano cover)\\b")
    )

    /**
     * Lowercases, strips diacritics and collapses punctuation to single spaces.
     */
    fun normalize(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD).replace(DIACRITICS, "")
        return decomposed.lowercase().replace(NON_ALNUM, " ").trim()
    }

    private fun tokens(input: String): List<String> = normalize(input).split(' ').filter { it.isNotEmpty() }

    internal fun titleCore(input: String): List<String> {
        val stripped = stripBracketed(input)
        return tokens(stripped).filter { it !in TITLE_NOISE }
    }

    internal fun detectFlags(candidateText: String): List<MatchFlag> {
        val normalized = normalize(candidateText)
        return FLAG_PATTERNS.mapNotNull { (flag, regex) -> if (regex.containsMatchIn(normalized)) flag else null }
    }

    internal fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev
            prev = cur
            cur = tmp
        }
        return prev[b.length]
    }

    private fun editSimilarity(a: String, b: String): Float {
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 0f
        return (1f - levenshtein(a, b).toFloat() / maxLen.toFloat()).coerceIn(0f, 1f)
    }

    /** Fraction of reference tokens that appear in the candidate token set. */
    private fun tokenCoverage(reference: List<String>, candidate: List<String>): Float {
        if (reference.isEmpty()) return 0f
        val candidateSet = candidate.toSet()
        val hits = reference.count { it in candidateSet }
        return hits.toFloat() / reference.size.toFloat()
    }

    private fun titleScore(target: AcquireTarget, candidate: AudioCandidate): Float {
        val ref = titleCore(target.title)
        val cand = titleCore(candidate.title)
        if (ref.isEmpty() || cand.isEmpty()) return 0f
        val lev = editSimilarity(ref.joinToString(" "), cand.joinToString(" "))
        val coverage = tokenCoverage(ref, cand)
        return (0.55f * lev + 0.45f * coverage).coerceIn(0f, 1f)
    }

    private fun normalizedUploader(uploader: String): String {
        var name = normalize(uploader)
        for (suffix in UPLOADER_SUFFIXES) {
            if (name.endsWith(suffix)) name = name.removeSuffix(suffix).trim()
        }
        return name
    }

    /** True for YouTube's auto-generated "<Artist> - Topic" label audio channels. */
    fun isTopicChannel(uploader: String): Boolean {
        val trimmed = uploader.trim()
        if (trimmed.length <= TOPIC_SUFFIX.length) return false
        if (!trimmed.endsWith(TOPIC_SUFFIX, ignoreCase = true)) return false
        return trimmed.substring(0, trimmed.length - TOPIC_SUFFIX.length).isNotBlank()
    }

    /** True when the candidate uploader is the artist's own (or Topic) channel. */
    fun isOfficialArtistChannel(artist: String, uploader: String): Boolean {
        val refArtist = normalize(artist)
        if (refArtist.isEmpty()) return false
        val channel = normalizedUploader(uploader)
        if (channel.isEmpty()) return false
        return channel == refArtist || editSimilarity(channel, refArtist) >= 0.9f
    }

    /** A candidate can be acquired automatically only when it is a strong, un-flagged match. */
    private fun isAutoAcquireReady(match: CandidateMatch): Boolean =
        match.confidence == MatchConfidence.HIGH &&
            match.flags.isEmpty() &&
            !hasDurationGap(match)

    /**
     * Picks the single candidate that is safe to acquire without asking the user:
     * an official "<Artist> - Topic" upload first, then the artist's own channel upload.
     * Returns null when no verified official source exists, so the UI falls back to manual picking.
     */
    fun pickAutoCandidate(target: AcquireTarget, ranked: List<ScoredCandidate>): ScoredCandidate? {
        ranked.firstOrNull { isTopicChannel(it.candidate.uploader) && isAutoAcquireReady(it.match) }
            ?.let { return it }
        return ranked.firstOrNull {
            isOfficialArtistChannel(target.artist, it.candidate.uploader) && isAutoAcquireReady(it.match)
        }
    }

    private fun artistScore(target: AcquireTarget, candidate: AudioCandidate): Float {
        val refArtist = normalize(target.artist)
        if (refArtist.isEmpty()) return UNKNOWN_DURATION_SCORE
        val refTokens = refArtist.split(' ').filter { it.isNotEmpty() && it !in TITLE_NOISE }
        if (refTokens.isEmpty()) return UNKNOWN_DURATION_SCORE

        val uploader = normalizedUploader(candidate.uploader)
        val candTitleTokens = tokens(candidate.title)
        val candTokens = uploader.split(' ').filter { it.isNotEmpty() } + candTitleTokens
        val candSet = candTokens.toSet()

        val uploaderExact = uploader == refArtist || editSimilarity(uploader, refArtist) >= 0.9f
        val titleContains = tokenCoverage(refTokens, candTitleTokens) >= 0.99f
        val tokensInUploader = tokenCoverage(refTokens, uploader.split(' ').filter { it.isNotEmpty() })
        val tokensAnywhere = tokenCoverage(refTokens, candTokens)

        return when {
            uploaderExact -> 1f
            titleContains -> 0.95f
            tokensInUploader >= 0.66f -> (0.8f * tokensInUploader + 0.2f)
            tokensAnywhere >= 0.66f -> 0.85f * tokensAnywhere
            else -> {
                val lev = editSimilarity(uploader, refArtist)
                val combined = max(tokensAnywhere, lev * 0.8f)
                if (candSet.isEmpty()) 0f else combined.coerceIn(0f, 0.7f)
            }
        }.coerceIn(0f, 1f)
    }

    private fun durationScore(target: AcquireTarget, candidate: AudioCandidate): Float {
        val ref = target.durationSec
        val cand = candidate.durationSec
        if (ref <= 0 || cand <= 0) return UNKNOWN_DURATION_SCORE
        val delta = abs(ref - cand)
        if (delta <= DURATION_GRACE_SEC) return 1f
        val scale = max(20f, ref * 0.15f)
        return (1f - (delta - DURATION_GRACE_SEC) / scale).coerceIn(0f, 1f)
    }

    private fun albumScore(target: AcquireTarget, candidate: AudioCandidate, flags: List<MatchFlag>): Float {
        if (flags.isNotEmpty()) return ALBUM_FLAGGED_SCORE
        val albumTokens = tokens(target.album)
        if (albumTokens.isEmpty()) return NEUTRAL_ALBUM_SCORE
        val candTokens = tokens(candidate.title)
        val mentioned = tokenCoverage(albumTokens, candTokens) >= 0.75f
        return if (mentioned) ALBUM_MATCH_SCORE else NEUTRAL_ALBUM_SCORE
    }

    fun score(target: AcquireTarget, candidate: AudioCandidate): CandidateMatch {
        val flags = detectFlags("${candidate.title} ${candidate.uploader}")
        val tScore = titleScore(target, candidate)
        val aScore = artistScore(target, candidate)
        val dScore = durationScore(target, candidate)
        val alScore = albumScore(target, candidate, flags)

        var weighted = WEIGHT_TITLE * tScore +
            WEIGHT_ARTIST * aScore +
            WEIGHT_DURATION * dScore +
            WEIGHT_ALBUM * alScore
        if (flags.isNotEmpty()) weighted *= VERSION_PENALTY
        val finalScore = weighted.coerceIn(0f, 1f)

        val deltaSec = if (target.durationSec > 0 && candidate.durationSec > 0) {
            abs(target.durationSec - candidate.durationSec)
        } else {
            -1
        }

        val confidence = when {
            finalScore >= HIGH_THRESHOLD && flags.isEmpty() && dScore >= 0.6f -> MatchConfidence.HIGH
            finalScore >= MEDIUM_THRESHOLD -> MatchConfidence.MEDIUM
            else -> MatchConfidence.LOW
        }

        return CandidateMatch(
            score = finalScore,
            titleScore = tScore,
            artistScore = aScore,
            durationScore = dScore,
            albumScore = alScore,
            flags = flags,
            durationDeltaSec = deltaSec,
            confidence = confidence
        )
    }

    /** Scores every candidate and returns them ordered best-first (stable for ties). */
    fun rank(target: AcquireTarget, candidates: List<AudioCandidate>): List<ScoredCandidate> =
        candidates
            .map { ScoredCandidate(it, score(target, it)) }
            .sortedByDescending { it.match.score }

    /** True when the duration gap is large enough to warn the user in the UI. */
    fun hasDurationGap(match: CandidateMatch): Boolean =
        match.durationDeltaSec > DURATION_WARN_DELTA_SEC
}
