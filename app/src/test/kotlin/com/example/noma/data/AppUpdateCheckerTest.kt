package com.example.noma.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun compareVersionsHandlesPatchMinorMajorAndZeroPadding() {
        assertTrue(AppUpdateChecker.compareVersions("v1.0.1", "1.0") > 0)
        assertTrue(AppUpdateChecker.compareVersions("v1.1.0", "1.0") > 0)
        assertTrue(AppUpdateChecker.compareVersions("2.0", "1.9.9") > 0)
        assertEquals(0, AppUpdateChecker.compareVersions("v1.0.0", "1.0"))
        assertTrue(AppUpdateChecker.compareVersions("v1.0.0", "1.1.0") < 0)
        assertEquals(0, AppUpdateChecker.compareVersions("v1.2.0-beta1", "1.2.0"))
    }

    @Test
    fun parseLatestReleaseJsonExtractsApkAssetAndNotes() {
        val sampleJson = """
            {
              "tag_name": "v1.1.0",
              "name": "Noma v1.1.0 — PC Connect",
              "body": "- Added PC Connect\n- Added GitHub update checker",
              "html_url": "https://github.com/sammdavid/Noma-Music-Player/releases/tag/v1.1.0",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "notes.txt",
                  "size": 128,
                  "browser_download_url": "https://example.com/notes.txt"
                },
                {
                  "name": "Noma-v1.1.0.apk",
                  "size": 8320000,
                  "browser_download_url": "https://github.com/sammdavid/Noma-Music-Player/releases/download/v1.1.0/Noma-v1.1.0.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = AppUpdateChecker.parseLatestReleaseJson(sampleJson)
        assertNotNull(parsed)
        assertEquals("v1.1.0", parsed!!.tagName)
        assertEquals("1.1.0", parsed.versionName)
        assertEquals("Noma v1.1.0 — PC Connect", parsed.title)
        assertEquals(
            "https://github.com/sammdavid/Noma-Music-Player/releases/download/v1.1.0/Noma-v1.1.0.apk",
            parsed.apkDownloadUrl
        )
        assertEquals(8320000L, parsed.apkSizeBytes)
    }

    @Test
    fun parseLatestReleaseJsonIgnoresDraftsAndPrereleases() {
        val prereleaseJson = """
            {
              "tag_name": "v1.2.0-rc1",
              "draft": false,
              "prerelease": true,
              "assets": []
            }
        """.trimIndent()
        assertNull(AppUpdateChecker.parseLatestReleaseJson(prereleaseJson))
    }

    @Test
    fun cachedReleaseRoundTripPreservesFields() {
        val original = AppReleaseInfo(
            tagName = "v1.2.0",
            versionName = "1.2.0",
            title = "Noma v1.2.0",
            releaseNotes = "- In-app updater\n- Minimalist onboarding",
            htmlUrl = "https://github.com/sammdavid/Noma-Music-Player/releases/tag/v1.2.0",
            apkDownloadUrl = "https://github.com/sammdavid/Noma-Music-Player/releases/download/v1.2.0/Noma-v1.2.0.apk",
            apkSizeBytes = 12_345_678L
        )
        val encoded = AppUpdateChecker.serializeCachedRelease(original)
        val decoded = AppUpdateChecker.deserializeCachedRelease(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun downloaderSanitizesTagAndCalculatesProgress() {
        assertEquals("noma-v1.2.0.apk", AppUpdateDownloader.apkFileName("v1.2.0"))
        assertEquals("noma-v1.2.0_beta.apk", AppUpdateDownloader.apkFileName(" ../v1.2.0/beta "))
        assertNull(AppUpdateDownloader.calculateProgress(500L, -1L))
        assertNull(AppUpdateDownloader.calculateProgress(500L, 0L))
        assertEquals(0.5f, AppUpdateDownloader.calculateProgress(500L, 1000L)!!, 0.0001f)
        assertEquals(1.0f, AppUpdateDownloader.calculateProgress(1500L, 1000L)!!, 0.0001f)
    }
}
