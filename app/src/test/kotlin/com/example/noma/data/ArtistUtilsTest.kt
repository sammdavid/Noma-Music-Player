package com.example.noma.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ArtistUtilsTest {

    @Test
    fun splitArtistNames_preservesAmpersandDuosAndSplitsFeatures() {
        assertEquals(listOf("Simon & Garfunkel", "Guest"), splitArtistNames("Simon & Garfunkel feat. Guest"))
        assertEquals(listOf("Artist A", "Artist B", "Artist C"), splitArtistNames("Artist A, Artist B x Artist C"))
        assertEquals(listOf("Unknown Artist"), splitArtistNames("   "))
    }

    @Test
    fun primaryArtistNames_ignoresFeaturedArtists() {
        assertEquals(listOf("Main Artist"), primaryArtistNames("Main Artist feat. Guest A, Guest B"))
        assertEquals(listOf("Artist A", "Artist B"), primaryArtistNames("Artist A, Artist B featuring Guest C"))
        assertEquals(listOf("Main Artist"), primaryArtistNames("Main Artist (feat. Guest A)"))
        assertEquals(listOf("Main Artist"), primaryArtistNames("Main Artist [ft. Guest A]"))
        assertEquals(listOf("Little Feat"), primaryArtistNames("Little Feat"))
    }

    @Test
    fun splitArtistNames_stripsParenthesesAroundFeatures() {
        assertEquals(listOf("Artist A", "Artist B"), splitArtistNames("Artist A (feat. Artist B)"))
        assertEquals(listOf("Artist A", "Artist B"), splitArtistNames("Artist A [ft. Artist B]"))
    }

    @Test
    fun stripFeaturedFromTitle_removesFeatureClausesAndPreservesOthers() {
        assertEquals("Song", stripFeaturedFromTitle("Song (feat. Artist B)"))
        assertEquals("Song", stripFeaturedFromTitle("Song [ft. Artist B]"))
        assertEquals("Song", stripFeaturedFromTitle("Song (Featuring Artist B & C)"))
        assertEquals("Song (Remix)", stripFeaturedFromTitle("Song (feat. B) (Remix)"))
        assertEquals("Song - Radio Edit", stripFeaturedFromTitle("Song  (feat. B)  - Radio Edit"))
        assertEquals("Song (Live at MSG)", stripFeaturedFromTitle("Song (Live at MSG)"))
        assertEquals("Song (2024 Remaster)", stripFeaturedFromTitle("Song (2024 Remaster)"))
        assertEquals("Stay (with You)", stripFeaturedFromTitle("Stay (with You)"))
        assertEquals("Little Feat", stripFeaturedFromTitle("Little Feat"))
        assertEquals("(feat. Artist B)", stripFeaturedFromTitle("(feat. Artist B)"))
        assertEquals("Song (feat. B", stripFeaturedFromTitle("Song (feat. B"))
        assertEquals("", stripFeaturedFromTitle("   "))
    }

    @Test
    fun extractReleaseYear_parsesMonthDayYearIsoAndFallback() {
        assertEquals("2004", extractReleaseYear("Mar 23, 2004", null))
        assertEquals("2004", extractReleaseYear("Nov 16, 2004", 2004))
        assertEquals("1999", extractReleaseYear("Oct 19, 1999", null))
        assertEquals("2026", extractReleaseYear("2026-05-01", null))
        assertEquals("2017", extractReleaseYear(null, 2017))
        assertEquals(null, extractReleaseYear("Unknown", null))
    }

    @Test
    fun resolveAlbumArtistName_handlesFeaturedTracksAndCompilations() {
        // Billie Eilish "dont smile at me" (8 solo tracks + 1 collab track)
        val dontSmileAtMe = List(8) { "Billie Eilish" } + listOf("Billie Eilish, Vince Staples")
        assertEquals("Billie Eilish", resolveAlbumArtistName(dontSmileAtMe))

        // Explicit albumArtist wins even with multiple guests
        assertEquals(
            "Metro Boomin",
            resolveAlbumArtistName(
                artistCredits = listOf("Metro Boomin, Swae Lee", "Future, Don Toliver", "Metro Boomin, A\$AP Rocky"),
                albumArtists = listOf("Metro Boomin", "Metro Boomin", "Metro Boomin")
            )
        )

        // True compilation soundtrack resolves to Various Artists
        val spiderVerse = listOf("Post Malone, Swae Lee", "Blackway, Black Caviar", "Juice WRLD", "Lil Wayne")
        assertEquals("Various Artists", resolveAlbumArtistName(spiderVerse))
    }
}
