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
}
