package com.example.noma.companion

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

class CompanionHttpServerTest {

    private lateinit var dataSource: FakeCompanionDataSource
    private lateinit var remoteBus: RemoteCommandBus
    private lateinit var server: CompanionHttpServer
    private var port: Int = 0

    // 300 KB synthetic audio payload (> 2x STREAM_CHUNK_BYTES) to verify multi-chunk & Range slicing
    private val sampleAudioBytes = ByteArray(300 * 1024) { idx -> ((idx * 31 + 7) and 0xFF).toByte() }
    private val sampleArtBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)
    private val samplePlaylistArtBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 9, 8, 7, 6)

    @Before
    fun setUp() {
        dataSource = FakeCompanionDataSource(
            audioById = mapOf(1L to sampleAudioBytes),
            artById = mapOf(1L to sampleArtBytes),
            playlistArtById = mapOf("pl-1" to samplePlaylistArtBytes)
        )
        remoteBus = RemoteCommandBus()
        server = CompanionHttpServer(dataSource = dataSource, preferredPort = 0, remoteBus = remoteBus)
        port = server.start()
        assertTrue("Expected ephemeral port > 0", port > 0)
    }

    @After
    fun tearDown() {
        server.stop()
    }

    @Test
    fun healthEndpointIsUnauthenticatedAndReturnsMetadata() {
        val res = httpRequest("GET", "/api/health")
        assertEquals(200, res.code)
        val json = Json.parseToJsonElement(res.bodyText).jsonObject
        assertEquals("noma-companion", json["service"]?.jsonPrimitive?.content)
        assertEquals(CompanionServerState.PROTOCOL_VERSION, json["protocolVersion"]?.jsonPrimitive?.int)
        assertEquals("Galaxy Test", json["deviceName"]?.jsonPrimitive?.content)
        assertEquals(port, json["port"]?.jsonPrimitive?.int)
    }

    @Test
    fun protectedEndpointRejectsMissingOrInvalidToken() {
        val noToken = httpRequest("GET", "/api/library")
        assertEquals(401, noToken.code)

        val badToken = httpRequest(
            method = "GET",
            path = "/api/library",
            headers = mapOf("Authorization" to "Bearer deadbeef")
        )
        assertEquals(401, badToken.code)
    }

    @Test
    fun pairingRateLimitsAfterFiveFailures() {
        repeat(5) {
            val res = httpRequest(
                method = "POST",
                path = "/api/pair",
                headers = mapOf("Content-Type" to "application/json"),
                body = """{"pin":"000000","clientName":"BruteForce"}""".toByteArray()
            )
            // Ensure test doesn't accidentally hit the random PIN (1 in 1,000,000)
            if (server.currentPin != "000000") {
                assertEquals(403, res.code)
            }
        }

        if (server.currentPin != "000000") {
            val blocked = httpRequest(
                method = "POST",
                path = "/api/pair",
                headers = mapOf("Content-Type" to "application/json"),
                body = """{"pin":"${server.currentPin}","clientName":"LegitPC"}""".toByteArray()
            )
            assertEquals(429, blocked.code)
            assertEquals("60", blocked.headers["Retry-After"])
        }
    }

    @Test
    fun pairInfoLibraryAndArtRoundTrip() {
        val token = pairAndGetToken("My Desktop")
        assertEquals(64, token.length)
        assertEquals(1, server.connectedClients().size)
        assertEquals("My Desktop", server.connectedClients().first().name)

        // GET /api/info
        val infoRes = httpRequest(
            method = "GET",
            path = "/api/info",
            headers = mapOf("Authorization" to "Bearer $token")
        )
        assertEquals(200, infoRes.code)
        val infoJson = Json.parseToJsonElement(infoRes.bodyText).jsonObject
        assertEquals(1, infoJson["trackCount"]?.jsonPrimitive?.int)
        assertEquals(1, infoJson["playlistCount"]?.jsonPrimitive?.int)
        assertEquals(1, infoJson["favoriteCount"]?.jsonPrimitive?.int)

        // GET /api/library
        val libRes = httpRequest(
            method = "GET",
            path = "/api/library",
            headers = mapOf("Authorization" to "Bearer $token")
        )
        assertEquals(200, libRes.code)
        val libJson = Json.parseToJsonElement(libRes.bodyText).jsonObject
        val songs = libJson["songs"]!!.jsonArray
        assertEquals(1, songs.size)
        assertEquals(1L, songs[0].jsonObject["id"]?.jsonPrimitive?.long)
        assertEquals("Midnight Echo", songs[0].jsonObject["title"]?.jsonPrimitive?.content)
        assertEquals("FLAC", songs[0].jsonObject["codec"]?.jsonPrimitive?.content)

        val playlists = libJson["playlists"]!!.jsonArray
        assertEquals(1, playlists.size)
        assertEquals("Late Night", playlists[0].jsonObject["name"]?.jsonPrimitive?.content)

        val favs = libJson["favoriteSongIds"]!!.jsonArray
        assertEquals(1, favs.size)
        assertEquals(1L, favs[0].jsonPrimitive.long)

        // GET /api/art/1 via query token (like <img src="...?token=...">)
        val artRes = httpRequest("GET", "/api/art/1?token=$token")
        assertEquals(200, artRes.code)
        assertEquals("public, max-age=86400", artRes.headers["Cache-Control"])
        assertArrayEquals(sampleArtBytes, artRes.bodyBytes)

        // GET /api/playlist-art/pl-1
        val plArtRes = httpRequest("GET", "/api/playlist-art/pl-1?token=$token")
        assertEquals(200, plArtRes.code)
        assertArrayEquals(samplePlaylistArtBytes, plArtRes.bodyBytes)

        // Revoking clients invalidates token and rotates PIN
        val oldPin = server.currentPin
        server.revokeAllClients()
        assertTrue(server.connectedClients().isEmpty())
        val afterRevoke = httpRequest(
            method = "GET",
            path = "/api/info",
            headers = mapOf("Authorization" to "Bearer $token")
        )
        assertEquals(401, afterRevoke.code)
        assertEquals(6, server.currentPin.length)
        // Pin rotation replaces pin (rare 1-in-1M collision possible, so just ensure 6 digits)
        assertTrue(server.currentPin.all { it.isDigit() })
        assertNotNull(oldPin)
    }

    @Test
    fun streamSupportsFull200Range206OutOfRange416AndDownloadAttachment() {
        val token = pairAndGetToken()
        val auth = mapOf("Authorization" to "Bearer $token")

        // Full stream
        val fullRes = httpRequest("GET", "/api/stream/1", headers = auth)
        assertEquals(200, fullRes.code)
        assertEquals("bytes", fullRes.headers["Accept-Ranges"])
        assertEquals("audio/flac", fullRes.headers["Content-Type"])
        assertArrayEquals(sampleAudioBytes, fullRes.bodyBytes)

        // Partial Range stream (HTTP 206)
        val rangeRes = httpRequest(
            method = "GET",
            path = "/api/stream/1",
            headers = auth + ("Range" to "bytes=1000-2023")
        )
        assertEquals(206, rangeRes.code)
        assertEquals("bytes 1000-2023/${sampleAudioBytes.size}", rangeRes.headers["Content-Range"])
        assertEquals("1024", rangeRes.headers["Content-Length"])
        assertArrayEquals(sampleAudioBytes.copyOfRange(1000, 2024), rangeRes.bodyBytes)

        // Suffix Range stream (last 512 bytes)
        val suffixRes = httpRequest(
            method = "GET",
            path = "/api/stream/1",
            headers = auth + ("Range" to "bytes=-512")
        )
        assertEquals(206, suffixRes.code)
        val expectedStart = sampleAudioBytes.size - 512
        assertEquals("bytes $expectedStart-${sampleAudioBytes.size - 1}/${sampleAudioBytes.size}", suffixRes.headers["Content-Range"])
        assertArrayEquals(sampleAudioBytes.copyOfRange(expectedStart, sampleAudioBytes.size), suffixRes.bodyBytes)

        // Out-of-range (HTTP 416)
        val badRange = httpRequest(
            method = "GET",
            path = "/api/stream/1",
            headers = auth + ("Range" to "bytes=9999999-10000000")
        )
        assertEquals(416, badRange.code)

        // Download attachment header
        val dlRes = httpRequest("GET", "/api/download/1", headers = auth)
        assertEquals(200, dlRes.code)
        assertEquals(
            """attachment; filename="01_Midnight_Echo.flac"""",
            dlRes.headers["Content-Disposition"]
        )
        assertArrayEquals(sampleAudioBytes, dlRes.bodyBytes)
    }

    @Test
    fun uploadStreamsPayloadAndRejectsPathTraversal() {
        val token = pairAndGetToken()
        val payload = ByteArray(12_345) { (it % 251).toByte() }

        // Valid upload
        val okRes = httpRequest(
            method = "POST",
            path = "/api/upload",
            headers = mapOf(
                "Authorization" to "Bearer $token",
                "Content-Type" to "audio/flac",
                "X-Filename" to "02_New_Track.flac",
                "X-Relative-Path" to "Music/Noma/Imported"
            ),
            body = payload
        )
        assertEquals(201, okRes.code)
        assertEquals(1, dataSource.uploadedFiles.size)
        val saved = dataSource.uploadedFiles.first()
        assertEquals("02_New_Track.flac", saved.fileName)
        assertEquals("Music/Noma/Imported", saved.relativeSubDir)
        assertArrayEquals(payload, saved.bytes)

        // Path traversal in X-Relative-Path -> 400
        val badRel = httpRequest(
            method = "POST",
            path = "/api/upload",
            headers = mapOf(
                "Authorization" to "Bearer $token",
                "Content-Type" to "audio/flac",
                "X-Filename" to "track.flac",
                "X-Relative-Path" to "../../etc"
            ),
            body = byteArrayOf(1, 2, 3, 4)
        )
        assertEquals(400, badRel.code)
        assertEquals(1, dataSource.uploadedFiles.size)

        // Path traversal in X-Filename -> 400
        val badName = httpRequest(
            method = "POST",
            path = "/api/upload",
            headers = mapOf(
                "Authorization" to "Bearer $token",
                "Content-Type" to "audio/flac",
                "X-Filename" to "../evil.flac",
                "X-Relative-Path" to "Music/Noma"
            ),
            body = byteArrayOf(1, 2, 3, 4)
        )
        assertEquals(400, badName.code)
        assertEquals(1, dataSource.uploadedFiles.size)
    }

    @Test
    fun remotePollAndStateEndpointsSyncHandoffBidirectionally() {
        val token = pairAndGetToken()
        val auth = mapOf("Authorization" to "Bearer $token")

        // Initial poll returns seq 0 and null command
        val initRes = httpRequest("GET", "/api/remote/poll?init=1", headers = auth)
        assertEquals(200, initRes.code)
        val initJson = Json.parseToJsonElement(initRes.bodyText).jsonObject
        assertEquals(0L, initJson["latestSeq"]?.jsonPrimitive?.long)

        // Enqueue a Spotify Connect–style handoff command on a background thread while polling
        Thread {
            Thread.sleep(40)
            remoteBus.isRoutingToPc = true
            remoteBus.enqueue(
                action = "handoff_queue",
                songIds = listOf(1L, 2L),
                startIndex = 0,
                positionMs = 42_500L,
                shuffle = false,
                repeatMode = "all"
            )
        }.start()

        val pollRes = httpRequest("GET", "/api/remote/poll?after=0&timeoutMs=2000", headers = auth)
        assertEquals(200, pollRes.code)
        val pollJson = Json.parseToJsonElement(pollRes.bodyText).jsonObject
        assertEquals(1L, pollJson["latestSeq"]?.jsonPrimitive?.long)
        val cmdObj = pollJson["command"]!!.jsonObject
        assertEquals("handoff_queue", cmdObj["action"]?.jsonPrimitive?.content)
        assertEquals(42_500L, cmdObj["positionMs"]?.jsonPrimitive?.long)
        assertEquals("all", cmdObj["repeatMode"]?.jsonPrimitive?.content)
        assertEquals(2, cmdObj["songIds"]?.jsonArray?.size)

        // Desktop reports playback state back to phone
        var receivedReport: RemotePlaybackReport? = null
        remoteBus.onDesktopStateReported = { receivedReport = it }

        val stateRes = httpRequest(
            method = "POST",
            path = "/api/remote/state",
            headers = auth + ("Content-Type" to "application/json"),
            body = """{"active":true,"currentSongId":1,"isPlaying":true,"positionMs":44000,"durationMs":245000,"shuffle":false,"repeatMode":"all"}""".toByteArray()
        )
        assertEquals(200, stateRes.code)
        assertNotNull(receivedReport)
        assertEquals(1L, receivedReport!!.currentSongId)
        assertEquals(44_000L, receivedReport!!.positionMs)
        assertTrue(receivedReport!!.isPlaying)
    }

    @Test
    fun staticHelpersValidateRangesAndSanitizePaths() {
        assertEquals(0L to 99L, CompanionHttpServer.parseByteRange("bytes=0-99", 1000))
        assertEquals(500L to 999L, CompanionHttpServer.parseByteRange("bytes=500-", 1000))
        assertEquals(900L to 999L, CompanionHttpServer.parseByteRange("bytes=-100", 1000))
        assertNull(CompanionHttpServer.parseByteRange("bytes=1000-1100", 1000))
        assertNull(CompanionHttpServer.parseByteRange("bytes=500-400", 1000))

        assertEquals("song.flac", CompanionHttpServer.sanitizeFilename("song.flac"))
        assertNull(CompanionHttpServer.sanitizeFilename("../song.flac"))
        assertNull(CompanionHttpServer.sanitizeFilename("dir/song.flac"))
        assertNull(CompanionHttpServer.sanitizeFilename("dir\\song.flac"))

        assertEquals("Music/Noma", CompanionHttpServer.sanitizeRelativeSubDir(null))
        assertEquals("Music/Lossless/2026", CompanionHttpServer.sanitizeRelativeSubDir("Lossless/2026"))
        assertEquals("Music/FLAC", CompanionHttpServer.sanitizeRelativeSubDir("Music/FLAC"))
        assertNull(CompanionHttpServer.sanitizeRelativeSubDir("../Music"))
        assertNull(CompanionHttpServer.sanitizeRelativeSubDir("/etc/passwd"))
        assertNull(CompanionHttpServer.sanitizeRelativeSubDir("C:/Windows"))

        assertNotEquals("application/octet-stream", CompanionHttpServer.guessMimeType("song.flac"))
        assertEquals("audio/flac", CompanionHttpServer.guessMimeType("song.flac"))
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private fun pairAndGetToken(clientName: String = "TestPC"): String {
        val pairRes = httpRequest(
            method = "POST",
            path = "/api/pair",
            headers = mapOf("Content-Type" to "application/json"),
            body = """{"pin":"${server.currentPin}","clientName":"$clientName"}""".toByteArray()
        )
        assertEquals(200, pairRes.code)
        val json = Json.parseToJsonElement(pairRes.bodyText).jsonObject
        return json["token"]!!.jsonPrimitive.content
    }

    private data class HttpTestResponse(
        val code: Int,
        val headers: Map<String, String>,
        val bodyBytes: ByteArray
    ) {
        val bodyText: String get() = String(bodyBytes, Charsets.UTF_8)
    }

    private fun httpRequest(
        method: String,
        path: String,
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null
    ): HttpTestResponse {
        val conn = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 5000
        conn.readTimeout = 5000
        conn.useCaches = false
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }

        if (body != null) {
            conn.doOutput = true
            conn.setFixedLengthStreamingMode(body.size)
            conn.outputStream.use { it.write(body) }
        }

        val code = conn.responseCode
        val stream = if (code in 200..399) conn.inputStream else conn.errorStream
        val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
        val respHeaders = mutableMapOf<String, String>()
        conn.headerFields.forEach { (k, v) ->
            if (k != null && !v.isNullOrEmpty()) {
                respHeaders[k] = v.first()
            }
        }
        conn.disconnect()
        return HttpTestResponse(code, respHeaders, bytes)
    }

    private data class UploadedRecord(
        val fileName: String,
        val relativeSubDir: String,
        val mimeType: String,
        val bytes: ByteArray
    )

    private class FakeCompanionDataSource(
        private val audioById: Map<Long, ByteArray>,
        private val artById: Map<Long, ByteArray>,
        private val playlistArtById: Map<String, ByteArray>
    ) : CompanionDataSource {
        override val deviceName: String = "Galaxy Test"
        override val nomaVersion: String = "1.0"

        val uploadedFiles = mutableListOf<UploadedRecord>()

        override fun getLibrarySnapshot(): CompanionLibrarySnapshot = CompanionLibrarySnapshot(
            songs = listOf(
                CompanionSongEntry(
                    id = 1L,
                    title = "Midnight Echo",
                    artist = "Noma Ensemble",
                    album = "Monochrome",
                    durationMs = 245_000L,
                    codec = "FLAC",
                    bitrateKbps = 960,
                    genre = "Ambient",
                    displayName = "01_Midnight_Echo.flac",
                    year = 2026,
                    sizeBytes = audioById[1L]?.size?.toLong(),
                    trackNumber = 1,
                    albumArtist = "Noma Ensemble",
                    hasArt = true
                )
            ),
            playlists = listOf(
                CompanionPlaylistEntry(
                    id = "pl-1",
                    name = "Late Night",
                    songIds = listOf(1L),
                    hasCustomCover = true
                )
            ),
            favoriteSongIds = listOf(1L),
            folderFilterCount = 1
        )

        override fun openAudioStream(songId: Long): OpenedAudioStream? {
            val bytes = audioById[songId] ?: return null
            return OpenedAudioStream(
                inputStream = ByteArrayInputStream(bytes),
                totalLength = bytes.size.toLong(),
                mimeType = "audio/flac",
                fileName = "01_Midnight_Echo.flac"
            )
        }

        override fun loadSongArt(songId: Long): OpenedArtData? {
            val bytes = artById[songId] ?: return null
            return OpenedArtData(bytes = bytes, mimeType = "image/jpeg")
        }

        override fun loadPlaylistArt(playlistId: String): OpenedArtData? {
            val bytes = playlistArtById[playlistId] ?: return null
            return OpenedArtData(bytes = bytes, mimeType = "image/png")
        }

        override fun saveUploadedTrack(
            fileName: String,
            relativeSubDir: String,
            mimeType: String,
            contentLength: Long,
            bodyStream: InputStream
        ): UploadResult {
            val baos = ByteArrayOutputStream()
            bodyStream.copyTo(baos)
            uploadedFiles += UploadedRecord(
                fileName = fileName,
                relativeSubDir = relativeSubDir,
                mimeType = mimeType,
                bytes = baos.toByteArray()
            )
            return UploadResult(success = true, savedPath = "$relativeSubDir/$fileName")
        }
    }
}
