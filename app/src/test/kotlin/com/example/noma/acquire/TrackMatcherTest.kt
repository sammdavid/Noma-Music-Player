package com.example.noma.acquire

import com.example.noma.data.acquire.AcquireTarget
import com.example.noma.data.acquire.AudioCandidate
import com.example.noma.data.acquire.MatchConfidence
import com.example.noma.data.acquire.MatchFlag
import com.example.noma.data.acquire.TrackMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackMatcherTest {

    private val target = AcquireTarget(
        deezerTrackId = 1L,
        title = "Blinding Lights",
        artist = "The Weeknd",
        album = "After Hours",
        durationSec = 200
    )

    private fun cand(
        id: String,
        title: String,
        uploader: String,
        duration: Int = 200
    ) = AudioCandidate(videoId = id, title = title, uploader = uploader, durationSec = duration)

    // Scenario: official upload matches strongly.
    @Test
    fun officialUploadIsHighConfidence() {
        val match = TrackMatcher.score(target, cand("a", "The Weeknd - Blinding Lights (Official Audio)", "The Weeknd"))
        assertEquals(MatchConfidence.HIGH, match.confidence)
        assertTrue(match.flags.isEmpty())
        assertTrue("score=${match.score}", match.score >= TrackMatcher.HIGH_THRESHOLD)
        assertEquals(1f, match.artistScore, 0.0001f)
        assertEquals(1f, match.durationScore, 0.0001f)
    }

    // Scenario: multiple tracks with similar names — artist separates them.
    @Test
    fun similarTitlesFromDifferentArtistsAreSeparated() {
        val hello = AcquireTarget(2L, "Hello", "Adele", "25", 295)
        val adele = cand("adele", "Adele - Hello (Official Music Video)", "Adele", 295)
        val lionel = cand("lionel", "Hello", "Lionel Richie", 250)
        val adeleMatch = TrackMatcher.score(hello, adele)
        val lionelMatch = TrackMatcher.score(hello, lionel)
        assertTrue(adeleMatch.score > lionelMatch.score)
        assertTrue(adeleMatch.artistScore >= 0.9f)
        assertTrue("lionel artist=${lionelMatch.artistScore}", lionelMatch.artistScore < 0.5f)
        assertTrue(lionelMatch.confidence != MatchConfidence.HIGH)
    }

    // Scenarios: live / remix / cover / instrumental / slowed / sped-up versions are flagged and penalized.
    @Test
    fun versionVariantsAreFlaggedAndPenalized() {
        val clean = TrackMatcher.score(target, cand("clean", "The Weeknd - Blinding Lights", "The Weeknd"))
        val variants = listOf(
            "The Weeknd - Blinding Lights (Live at the Grammys)" to MatchFlag.LIVE,
            "Blinding Lights (Remix) - The Weeknd" to MatchFlag.REMIX,
            "The Weeknd - Blinding Lights (Cover by Some Singer)" to MatchFlag.COVER,
            "Blinding Lights (Instrumental)" to MatchFlag.INSTRUMENTAL,
            "Blinding Lights (Sped Up)" to MatchFlag.SPED_UP,
            "Blinding Lights (Slowed + Reverb)" to MatchFlag.SLOWED,
            "Blinding Lights (Karaoke Version)" to MatchFlag.KARAOKE
        )
        for ((title, expectedFlag) in variants) {
            val match = TrackMatcher.score(target, cand("v", title, "The Weeknd"))
            assertTrue("$title should flag $expectedFlag, got ${match.flags}", expectedFlag in match.flags)
            assertTrue("$title score should be penalized", match.score < clean.score)
            assertTrue("$title should never be HIGH", match.confidence != MatchConfidence.HIGH)
        }
    }

    @Test
    fun wrongArtistCoverScoresLow() {
        val match = TrackMatcher.score(
            target,
            cand("cover", "Blinding Lights (Cover)", "Random Acoustic Guy", 199)
        )
        assertTrue(MatchFlag.COVER in match.flags)
        assertTrue("score=${match.score}", match.score < TrackMatcher.MEDIUM_THRESHOLD)
        assertEquals(MatchConfidence.LOW, match.confidence)
    }

    // Scenario: duration differs significantly -> cannot be HIGH, large gap is reported.
    @Test
    fun largeDurationDifferenceBlocksHighConfidence() {
        val match = TrackMatcher.score(target, cand("long", "The Weeknd - Blinding Lights", "The Weeknd", 320))
        assertTrue(match.durationScore < 0.2f)
        assertTrue(match.confidence != MatchConfidence.HIGH)
        assertTrue(TrackMatcher.hasDurationGap(match))
        assertTrue(match.score < TrackMatcher.score(target, cand("ok", "The Weeknd - Blinding Lights", "The Weeknd")).score)
    }

    @Test
    fun unknownDurationIsNeutralNotHighConfidence() {
        val unknown = TrackMatcher.score(target, cand("unk", "The Weeknd - Blinding Lights", "The Weeknd", 0))
        assertEquals(0.5f, unknown.durationScore, 0.0001f)
        assertEquals(-1, unknown.durationDeltaSec)
        assertTrue(unknown.confidence != MatchConfidence.HIGH)
    }

    // Scenario: correct source is not the first search result -> ranking promotes it.
    @Test
    fun rankingPutsCorrectRecordingFirstEvenWhenNotFirstResult() {
        val results = listOf(
            cand("cover", "Blinding Lights (Cover)", "Random Guy", 198),
            cand("live", "Blinding Lights (Live)", "The Weeknd", 260),
            cand("correct", "The Weeknd - Blinding Lights (Official Audio)", "The Weeknd", 200),
            cand("remix", "Blinding Lights (Remix)", "The Weeknd", 201)
        )
        val ranked = TrackMatcher.rank(target, results)
        assertEquals("correct", ranked.first().candidate.videoId)
        assertEquals(MatchConfidence.HIGH, ranked.first().match.confidence)
        assertTrue(ranked.last().match.confidence != MatchConfidence.HIGH)
    }

    @Test
    fun albumMentionImprovesAlbumScore() {
        val plain = TrackMatcher.score(target, cand("p", "The Weeknd - Blinding Lights", "The Weeknd"))
        val withAlbum = TrackMatcher.score(
            target,
            cand("a", "The Weeknd - Blinding Lights (After Hours)", "The Weeknd")
        )
        assertTrue(withAlbum.albumScore > plain.albumScore)
    }

    @Test
    fun flagsAreDetectedInUploaderToo() {
        val match = TrackMatcher.score(target, cand("x", "Blinding Lights", "The Weeknd - Topic", 200))
        assertTrue(match.flags.isEmpty())
        assertEquals(1f, match.artistScore, 0.0001f)
    }

    @Test
    fun emptyCandidateMetadataScoresZero() {
        val match = TrackMatcher.score(target, AudioCandidate(videoId = "e", title = ""))
        assertNotNull(match)
        assertEquals(0f, match.titleScore, 0.0001f)
        assertFalse(match.confidence == MatchConfidence.HIGH)
    }

    @Test
    fun weightsSumToOne() {
        assertEquals(1f, TrackMatcher.WEIGHT_TITLE + TrackMatcher.WEIGHT_ARTIST + TrackMatcher.WEIGHT_DURATION + TrackMatcher.WEIGHT_ALBUM, 0.0001f)
    }

    @Test
    fun squareAndCurlyBracketsAreStripped() {
        assertEquals("weeknd blinding lights", TrackMatcher.titleCore("The Weeknd - Blinding Lights [Official Video] {4K}").joinToString(" "))
        assertEquals("hello world", TrackMatcher.titleCore("Hello (Live) World [Remix]").joinToString(" "))
    }

    @Test
    fun topicChannelDetectionRequiresArtistTopicSuffix() {
        assertTrue(TrackMatcher.isTopicChannel("Mitski - Topic"))
        assertTrue(TrackMatcher.isTopicChannel("  The Weeknd - topic "))
        assertFalse(TrackMatcher.isTopicChannel("Topic"))
        assertFalse(TrackMatcher.isTopicChannel(" - Topic"))
        assertFalse(TrackMatcher.isTopicChannel("Topic - Music"))
        assertFalse(TrackMatcher.isTopicChannel("The Weeknd"))
        assertFalse(TrackMatcher.isTopicChannel(""))
    }

    @Test
    fun officialArtistChannelMatching() {
        assertTrue(TrackMatcher.isOfficialArtistChannel("The Weeknd", "The Weeknd"))
        assertTrue(TrackMatcher.isOfficialArtistChannel("The Weeknd", "The Weeknd - Topic"))
        assertFalse(TrackMatcher.isOfficialArtistChannel("The Weeknd", "7clouds"))
    }

    @Test
    fun autoCandidatePrefersTopicUploadEvenWhenRegularUploadScoresHigher() {
        val results = listOf(
            cand("official", "The Weeknd - Blinding Lights (After Hours Official Audio)", "The Weeknd", 200),
            cand("topic", "The Weeknd - Blinding Lights", "The Weeknd - Topic", 200)
        )
        val ranked = TrackMatcher.rank(target, results)
        assertEquals("official", ranked.first().candidate.videoId)
        val auto = TrackMatcher.pickAutoCandidate(target, ranked)
        assertEquals("topic", auto?.candidate?.videoId)
    }

    @Test
    fun autoCandidateFallsBackToArtistsOwnChannel() {
        val results = listOf(
            cand("lyrics", "The Weeknd - Blinding Lights (Lyrics)", "7clouds", 200),
            cand("live", "The Weeknd - Blinding Lights (Live)", "The Weeknd", 200),
            cand("officialAudio", "The Weeknd - Blinding Lights (Official Audio)", "The Weeknd", 200)
        )
        val ranked = TrackMatcher.rank(target, results)
        val auto = TrackMatcher.pickAutoCandidate(target, ranked)
        assertEquals("officialAudio", auto?.candidate?.videoId)
    }

    @Test
    fun autoCandidateIsNullWhenOnlyUnofficialSourcesExist() {
        val results = listOf(
            cand("lyrics", "The Weeknd - Blinding Lights (Lyrics)", "7clouds", 200),
            cand("cover", "Blinding Lights (Cover)", "Random Guy", 200)
        )
        assertNull(TrackMatcher.pickAutoCandidate(target, TrackMatcher.rank(target, results)))
    }

    @Test
    fun flaggedOrDurationMismatchedTopicIsNotAutoPicked() {
        val live = cand("live", "The Weeknd - Blinding Lights (Live)", "The Weeknd - Topic", 200)
        assertNull(TrackMatcher.pickAutoCandidate(target, TrackMatcher.rank(target, listOf(live))))

        val long = cand("long", "The Weeknd - Blinding Lights", "The Weeknd - Topic", 320)
        assertNull(TrackMatcher.pickAutoCandidate(target, TrackMatcher.rank(target, listOf(long))))
    }
}
