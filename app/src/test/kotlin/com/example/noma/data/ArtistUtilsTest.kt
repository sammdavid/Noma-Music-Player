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
}
