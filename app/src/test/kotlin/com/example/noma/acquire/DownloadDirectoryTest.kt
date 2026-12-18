package com.example.noma.acquire

import com.example.noma.data.acquire.DownloadDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadDirectoryTest {

    @Test
    fun normalizesRelativeNamesUnderMusic() {
        assertEquals("Music/Noma/", DownloadDirectory.normalize("Noma"))
        assertEquals("Music/Noma/", DownloadDirectory.normalize("Music/Noma"))
        assertEquals("Music/Noma/", DownloadDirectory.normalize("/Music/Noma/"))
        assertEquals("Music/Noma/", DownloadDirectory.normalize("music\\Noma"))
        assertEquals("Music/Noma/Opus/", DownloadDirectory.normalize("Music/Noma/Opus"))
        assertEquals("Music/", DownloadDirectory.normalize("Music"))
        assertEquals("Music/", DownloadDirectory.normalize("/music/"))
    }

    @Test
    fun rejectsBlankUnsafeOrDeepPaths() {
        assertNull(DownloadDirectory.normalize(""))
        assertNull(DownloadDirectory.normalize("   "))
        assertNull(DownloadDirectory.normalize(".."))
        assertNull(DownloadDirectory.normalize("Music/../Other"))
        assertNull(DownloadDirectory.normalize("Music/Bad:Name"))
        assertNull(DownloadDirectory.normalize("Music/a/b/c/d/e"))
        assertNull(DownloadDirectory.normalize("a".repeat(200)))
    }

    @Test
    fun treePathOnlyAcceptsPrimaryMusicFolders() {
        assertEquals("Music/Noma/", DownloadDirectory.fromTreePath("primary", "Music/Noma/"))
        assertEquals("Music/", DownloadDirectory.fromTreePath("external_primary", "Music/"))
        assertNull(DownloadDirectory.fromTreePath("primary", "Download/Noma/"))
        assertNull(DownloadDirectory.fromTreePath("1234-5678", "Music/Noma/"))
        assertNull(DownloadDirectory.fromTreePath("primary", ""))
    }

    @Test
    fun displayPathDropsTrailingSlash() {
        assertEquals("Music/Noma", DownloadDirectory.displayPath("Music/Noma/"))
        assertEquals("Music", DownloadDirectory.displayPath("Music/"))
        assertEquals("Music/Noma/Opus", DownloadDirectory.displayPath("Music/Noma/Opus/"))
    }
}
