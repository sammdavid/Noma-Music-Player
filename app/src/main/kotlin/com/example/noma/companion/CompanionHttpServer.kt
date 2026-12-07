package com.example.noma.companion

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight, zero-dependency HTTP/1.1 local companion server built on Kotlin Coroutines.
 *
 * Features:
 * - HTTP/1.1 Keep-Alive & CORS headers
 * - 6-digit PIN pairing (`POST /api/pair`) with per-IP brute-force rate limiting (5 fails / 60s)
 * - 256-bit Bearer token auth (header or `?token=` query param)
 * - Full `HTTP 206 Partial Content` (`Range: bytes=...`) streaming with 128 KB chunks
 * - Zero-OOM streaming `POST /api/upload` with path-traversal protection
 */
class CompanionHttpServer(
    private val dataSource: CompanionDataSource,
    private val preferredPort: Int = CompanionServerState.DEFAULT_PORT,
    private val remoteBus: RemoteCommandBus = CompanionBridge.remoteBus,
    private val onClientsChanged: (List<CompanionClient>) -> Unit = {}
) {
    private val secureRandom = SecureRandom()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    @Volatile
    var boundPort: Int = preferredPort
        private set

    @Volatile
    var currentPin: String = generatePin()
        private set

    // token -> CompanionClient
    private val activeTokens = ConcurrentHashMap<String, CompanionClient>()

    // remoteIp -> list of failure timestamps (ms)
    private val pairFailuresByIp = ConcurrentHashMap<String, MutableList<Long>>()

    fun start(): Int {
        if (serverSocket != null) return boundPort

        val sock = bindSocket(preferredPort)
        serverSocket = sock
        boundPort = sock.localPort

        acceptJob = scope.launch {
            while (isActive && !sock.isClosed) {
                val clientSocket = try {
                    sock.accept()
                } catch (_: SocketException) {
                    break
                } catch (_: IOException) {
                    if (sock.isClosed) break else continue
                }
                launch {
                    handleConnection(clientSocket)
                }
            }
        }
        return boundPort
    }

    fun stop() {
        remoteBus.wakeAll()
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        activeTokens.clear()
        pairFailuresByIp.clear()
        onClientsChanged(emptyList())
        scope.cancel()
    }

    fun rotatePin(): String {
        val next = generatePin()
        currentPin = next
        return next
    }

    fun revokeAllClients(): String {
        activeTokens.clear()
        onClientsChanged(emptyList())
        return rotatePin()
    }

    fun connectedClients(): List<CompanionClient> =
        activeTokens.values.sortedByDescending { it.lastSeenMs }

    private fun bindSocket(port: Int): ServerSocket {
        return try {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress("0.0.0.0", port))
            }
        } catch (_: IOException) {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress("0.0.0.0", 0))
            }
        }
    }

    private fun handleConnection(socket: Socket) {
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = SOCKET_IDLE_TIMEOUT_MS
            val remoteIp = socket.inetAddress?.hostAddress ?: "unknown"
            val input = BufferedInputStream(socket.getInputStream(), 16 * 1024)
            val output = BufferedOutputStream(socket.getOutputStream(), STREAM_CHUNK_BYTES)

            while (!socket.isClosed) {
                val request = try {
                    readHttpRequestHead(input)
                } catch (_: SocketTimeoutException) {
                    break
                } catch (_: EOFException) {
                    break
                } ?: break

                val keepAlive = shouldKeepAlive(request)
                val connectionStillReusable = dispatchRequest(request, input, output, remoteIp, keepAlive)
                output.flush()
                if (!keepAlive || !connectionStillReusable) {
                    break
                }
            }
        } catch (_: IOException) {
            // Client disconnected abruptly (e.g., cancelled seek or closed tab)
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun dispatchRequest(
        request: HttpRequestHead,
        input: InputStream,
        output: OutputStream,
        remoteIp: String,
        keepAlive: Boolean
    ): Boolean {
        val method = request.method
        val path = request.path

        if (method == "OPTIONS") {
            writeEmptyResponse(output, 204, "No Content", keepAlive)
            return true
        }

        // Unauthenticated health probe for discovery & USB localhost verification
        if (method == "GET" && path == "/api/health") {
            val json = buildJsonObject {
                put("service", "noma-companion")
                put("protocolVersion", CompanionServerState.PROTOCOL_VERSION)
                put("deviceName", dataSource.deviceName)
                put("nomaVersion", dataSource.nomaVersion)
                put("port", boundPort)
            }
            writeJsonResponse(output, 200, "OK", json, keepAlive)
            return true
        }

        // PIN Pairing endpoint
        if (method == "POST" && path == "/api/pair") {
            return handlePair(request, input, output, remoteIp, keepAlive)
        }

        // All remaining /api/* endpoints require valid Bearer token
        val token = extractBearerToken(request)
        val client = token?.let { activeTokens[it] }
        if (client == null) {
            // Drain small request body if present so keep-alive stays clean, or close socket
            val contentLength = request.contentLength
            if (contentLength > 0L && contentLength <= 64 * 1024) {
                drainExact(input, contentLength)
            }
            writeJsonError(output, 401, "Unauthorized", "Valid Bearer token required", keepAlive = contentLength <= 64 * 1024 && keepAlive)
            return contentLength <= 64 * 1024
        }

        // Refresh client last-seen timestamp
        val now = System.currentTimeMillis()
        if (now - client.lastSeenMs > 5_000L) {
            activeTokens[token] = client.copy(lastSeenMs = now)
            onClientsChanged(connectedClients())
        }

        return when {
            method == "GET" && path == "/api/info" -> {
                val snap = dataSource.getLibrarySnapshot()
                val json = buildJsonObject {
                    put("deviceName", dataSource.deviceName)
                    put("nomaVersion", dataSource.nomaVersion)
                    put("protocolVersion", CompanionServerState.PROTOCOL_VERSION)
                    put("port", boundPort)
                    put("trackCount", snap.songs.size)
                    put("playlistCount", snap.playlists.size)
                    put("favoriteCount", snap.favoriteSongIds.size)
                    put("folderFilterCount", snap.folderFilterCount)
                }
                writeJsonResponse(output, 200, "OK", json, keepAlive)
                true
            }

            method == "GET" && path == "/api/library" -> {
                val snap = dataSource.getLibrarySnapshot()
                val root = buildJsonObject {
                    put(
                        "songs",
                        buildJsonArray {
                            snap.songs.forEach { s ->
                                add(
                                    buildJsonObject {
                                        put("id", s.id)
                                        put("title", s.title)
                                        put("artist", s.artist)
                                        put("album", s.album)
                                        put("duration", s.durationMs)
                                        if (s.codec != null) put("codec", s.codec) else put("codec", JsonNull)
                                        if (s.bitrateKbps != null) put("bitrate", s.bitrateKbps) else put("bitrate", JsonNull)
                                        if (s.genre != null) put("genre", s.genre) else put("genre", JsonNull)
                                        if (s.displayName != null) put("displayName", s.displayName) else put("displayName", JsonNull)
                                        if (s.year != null) put("year", s.year) else put("year", JsonNull)
                                        if (s.sizeBytes != null) put("sizeBytes", s.sizeBytes) else put("sizeBytes", JsonNull)
                                        if (s.trackNumber != null) put("trackNumber", s.trackNumber) else put("trackNumber", JsonNull)
                                        if (s.albumArtist != null) put("albumArtist", s.albumArtist) else put("albumArtist", JsonNull)
                                        put("hasArt", s.hasArt)
                                    }
                                )
                            }
                        }
                    )
                    put(
                        "playlists",
                        buildJsonArray {
                            snap.playlists.forEach { pl ->
                                add(
                                    buildJsonObject {
                                        put("id", pl.id)
                                        put("name", pl.name)
                                        put("hasCustomCover", pl.hasCustomCover)
                                        put(
                                            "songIds",
                                            buildJsonArray {
                                                pl.songIds.forEach { add(it) }
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    )
                    put(
                        "favoriteSongIds",
                        buildJsonArray {
                            snap.favoriteSongIds.forEach { add(it) }
                        }
                    )
                }
                writeJsonResponse(output, 200, "OK", root, keepAlive)
                true
            }

            (method == "GET" || method == "HEAD") && path.startsWith("/api/art/") -> {
                val songId = path.removePrefix("/api/art/").toLongOrNull()
                if (songId == null) {
                    writeJsonError(output, 400, "Bad Request", "Invalid songId", keepAlive)
                    return true
                }
                val art = dataSource.loadSongArt(songId)
                if (art == null) {
                    writeJsonError(output, 404, "Not Found", "Artwork not found", keepAlive)
                    return true
                }
                writeBinaryResponse(
                    output = output,
                    bytes = art.bytes,
                    contentType = art.mimeType,
                    extraHeaders = mapOf("Cache-Control" to "public, max-age=86400"),
                    headOnly = method == "HEAD",
                    keepAlive = keepAlive
                )
                true
            }

            (method == "GET" || method == "HEAD") && path.startsWith("/api/playlist-art/") -> {
                val playlistId = decodePathSegment(path.removePrefix("/api/playlist-art/"))
                if (playlistId.isBlank()) {
                    writeJsonError(output, 400, "Bad Request", "Invalid playlistId", keepAlive)
                    return true
                }
                val art = dataSource.loadPlaylistArt(playlistId)
                if (art == null) {
                    writeJsonError(output, 404, "Not Found", "Playlist artwork not found", keepAlive)
                    return true
                }
                writeBinaryResponse(
                    output = output,
                    bytes = art.bytes,
                    contentType = art.mimeType,
                    extraHeaders = mapOf("Cache-Control" to "public, max-age=86400"),
                    headOnly = method == "HEAD",
                    keepAlive = keepAlive
                )
                true
            }

            (method == "GET" || method == "HEAD") && path.startsWith("/api/stream/") -> {
                val songId = path.removePrefix("/api/stream/").toLongOrNull()
                if (songId == null) {
                    writeJsonError(output, 400, "Bad Request", "Invalid songId", keepAlive)
                    return true
                }
                handleAudioStream(
                    songId = songId,
                    rangeHeader = request.headers["range"],
                    asAttachment = false,
                    headOnly = method == "HEAD",
                    output = output,
                    keepAlive = keepAlive
                )
            }

            (method == "GET" || method == "HEAD") && path.startsWith("/api/download/") -> {
                val songId = path.removePrefix("/api/download/").toLongOrNull()
                if (songId == null) {
                    writeJsonError(output, 400, "Bad Request", "Invalid songId", keepAlive)
                    return true
                }
                handleAudioStream(
                    songId = songId,
                    rangeHeader = request.headers["range"],
                    asAttachment = true,
                    headOnly = method == "HEAD",
                    output = output,
                    keepAlive = keepAlive
                )
            }

            method == "POST" && path == "/api/upload" -> {
                handleUpload(request, input, output, keepAlive)
            }

            method == "GET" && path == "/api/remote/poll" -> {
                handleRemotePoll(request, output, keepAlive)
            }

            method == "POST" && path == "/api/remote/state" -> {
                handleRemoteState(request, input, output, keepAlive)
            }

            else -> {
                writeJsonError(output, 404, "Not Found", "Unknown endpoint: $path", keepAlive)
                true
            }
        }
    }

    private fun handleRemotePoll(
        request: HttpRequestHead,
        output: OutputStream,
        keepAlive: Boolean
    ): Boolean {
        val isInit = request.queryParams["init"] == "1"
        val timeoutMs = request.queryParams["timeoutMs"]?.toLongOrNull()?.coerceIn(0L, 15_000L) ?: 10_000L
        val (latestSeq, cmd) = if (isInit) {
            remoteBus.initialPoll()
        } else {
            val afterSeq = request.queryParams["after"]?.toLongOrNull() ?: 0L
            remoteBus.awaitAfter(afterSeq, timeoutMs)
        }

        val json = buildJsonObject {
            put("latestSeq", latestSeq)
            put("isRoutingToPc", remoteBus.isRoutingToPc)
            if (cmd == null) {
                put("command", JsonNull)
            } else {
                put(
                    "command",
                    buildJsonObject {
                        put("seq", cmd.seq)
                        put("action", cmd.action)
                        put(
                            "songIds",
                            buildJsonArray {
                                cmd.songIds.forEach { add(it) }
                            }
                        )
                        put("startIndex", cmd.startIndex)
                        put("positionMs", cmd.positionMs)
                        if (cmd.shuffle != null) put("shuffle", cmd.shuffle) else put("shuffle", JsonNull)
                        if (cmd.repeatMode != null) put("repeatMode", cmd.repeatMode) else put("repeatMode", JsonNull)
                    }
                )
            }
        }
        writeJsonResponse(output, 200, "OK", json, keepAlive)
        return true
    }

    private fun handleRemoteState(
        request: HttpRequestHead,
        input: InputStream,
        output: OutputStream,
        keepAlive: Boolean
    ): Boolean {
        val contentLength = request.contentLength
        if (contentLength <= 0L || contentLength > 32 * 1024) {
            writeJsonError(output, 400, "Bad Request", "Expected JSON state body", keepAlive = false)
            return false
        }
        val bodyBytes = readExactBytes(input, contentLength.toInt())
        val payload = runCatching {
            Json.parseToJsonElement(String(bodyBytes, Charsets.UTF_8)).jsonObject
        }.getOrNull()
        if (payload == null) {
            writeJsonError(output, 400, "Bad Request", "Malformed JSON body", keepAlive)
            return true
        }

        val report = RemotePlaybackReport(
            active = payload["active"]?.jsonPrimitive?.booleanOrNull ?: true,
            currentSongId = payload["currentSongId"]?.jsonPrimitive?.longOrNull,
            isPlaying = payload["isPlaying"]?.jsonPrimitive?.booleanOrNull ?: false,
            positionMs = payload["positionMs"]?.jsonPrimitive?.longOrNull ?: 0L,
            durationMs = payload["durationMs"]?.jsonPrimitive?.longOrNull ?: 0L,
            shuffle = payload["shuffle"]?.jsonPrimitive?.booleanOrNull ?: false,
            repeatMode = payload["repeatMode"]?.jsonPrimitive?.contentOrNull ?: "off"
        )
        remoteBus.reportState(report)
        writeJsonResponse(output, 200, "OK", buildJsonObject { put("status", "ok") }, keepAlive)
        return true
    }

    private fun handlePair(
        request: HttpRequestHead,
        input: InputStream,
        output: OutputStream,
        remoteIp: String,
        keepAlive: Boolean
    ): Boolean {
        val contentLength = request.contentLength
        if (contentLength <= 0L || contentLength > 16 * 1024) {
            writeJsonError(output, 400, "Bad Request", "Expected JSON body with pin", keepAlive = false)
            return false
        }
        val bodyBytes = readExactBytes(input, contentLength.toInt())

        if (isRateLimited(remoteIp)) {
            writeJsonResponse(
                output = output,
                statusCode = 429,
                reason = "Too Many Requests",
                json = buildJsonObject {
                    put("error", "Too many failed PIN attempts. Try again in 60 seconds.")
                },
                keepAlive = keepAlive,
                extraHeaders = mapOf("Retry-After" to "60")
            )
            return true
        }

        val payload = runCatching {
            Json.parseToJsonElement(String(bodyBytes, Charsets.UTF_8)).jsonObject
        }.getOrNull()
        if (payload == null) {
            writeJsonError(output, 400, "Bad Request", "Malformed JSON body", keepAlive)
            return true
        }

        val pin = payload["pin"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val clientName = payload["clientName"]?.jsonPrimitive?.contentOrNull
            ?.trim()
            .orEmpty()
            .ifEmpty { "Noma Desktop" }
            .take(64)

        if (!constantTimeEquals(pin, currentPin)) {
            recordPairFailure(remoteIp)
            writeJsonError(output, 403, "Forbidden", "Invalid pairing PIN", keepAlive)
            return true
        }

        pairFailuresByIp.remove(remoteIp)
        val token = generateTokenHex()
        val now = System.currentTimeMillis()
        val client = CompanionClient(
            id = token.take(12),
            name = clientName,
            remoteAddress = remoteIp,
            pairedAtMs = now,
            lastSeenMs = now
        )
        activeTokens[token] = client
        onClientsChanged(connectedClients())

        val responseJson = buildJsonObject {
            put("token", token)
            put("deviceName", dataSource.deviceName)
            put("nomaVersion", dataSource.nomaVersion)
            put("protocolVersion", CompanionServerState.PROTOCOL_VERSION)
        }
        writeJsonResponse(output, 200, "OK", responseJson, keepAlive)
        return true
    }

    private fun handleAudioStream(
        songId: Long,
        rangeHeader: String?,
        asAttachment: Boolean,
        headOnly: Boolean,
        output: OutputStream,
        keepAlive: Boolean
    ): Boolean {
        val opened = dataSource.openAudioStream(songId)
        if (opened == null) {
            writeJsonError(output, 404, "Not Found", "Audio track not found", keepAlive)
            return true
        }

        opened.inputStream.use { rawStream ->
            val total = opened.totalLength
            if (total <= 0L) {
                writeJsonError(output, 500, "Internal Server Error", "Unknown audio length", keepAlive = false)
                return false
            }

            val parsedRange = if (!rangeHeader.isNullOrBlank()) {
                parseByteRange(rangeHeader, total)
            } else {
                null
            }

            if (!rangeHeader.isNullOrBlank() && parsedRange == null) {
                val headers = buildString {
                    append("HTTP/1.1 416 Range Not Satisfiable\r\n")
                    append("Content-Range: bytes */$total\r\n")
                    append("Content-Length: 0\r\n")
                    append(commonHeaders(keepAlive))
                    append("\r\n")
                }
                output.write(headers.toByteArray(Charsets.US_ASCII))
                return true
            }

            val start = parsedRange?.first ?: 0L
            val end = parsedRange?.second ?: (total - 1L)
            val lengthToSend = (end - start) + 1L
            val isPartial = parsedRange != null

            val statusLine = if (isPartial) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
            val headers = buildString {
                append(statusLine).append("\r\n")
                append("Content-Type: ").append(opened.mimeType).append("\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Content-Length: ").append(lengthToSend).append("\r\n")
                if (isPartial) {
                    append("Content-Range: bytes ").append(start).append('-').append(end).append('/').append(total).append("\r\n")
                }
                if (asAttachment) {
                    val safeName = sanitizeFilename(opened.fileName) ?: "track_$songId.audio"
                    append("Content-Disposition: attachment; filename=\"").append(safeName).append("\"\r\n")
                }
                append(commonHeaders(keepAlive))
                append("\r\n")
            }
            output.write(headers.toByteArray(Charsets.US_ASCII))

            if (headOnly) {
                return true
            }

            if (start > 0L) {
                val skipped = skipFully(rawStream, start)
                if (skipped < start) {
                    return false
                }
            }

            val buffer = ByteArray(STREAM_CHUNK_BYTES)
            var remaining = lengthToSend
            while (remaining > 0L) {
                val toRead = minOf(remaining, buffer.size.toLong()).toInt()
                val read = rawStream.read(buffer, 0, toRead)
                if (read <= 0) {
                    return false
                }
                output.write(buffer, 0, read)
                remaining -= read
            }
            return true
        }
    }

    private fun handleUpload(
        request: HttpRequestHead,
        input: InputStream,
        output: OutputStream,
        keepAlive: Boolean
    ): Boolean {
        val contentLength = request.contentLength
        if (contentLength <= 0L) {
            writeJsonError(output, 411, "Length Required", "Positive Content-Length header is required", keepAlive = false)
            return false
        }

        val rawFileName = request.headers["x-filename"]?.let { decodeHeaderValue(it) }
        val safeFileName = sanitizeFilename(rawFileName)
        if (safeFileName == null) {
            if (contentLength <= 64 * 1024) drainExact(input, contentLength)
            writeJsonError(output, 400, "Bad Request", "Missing or invalid X-Filename header", keepAlive = contentLength <= 64 * 1024 && keepAlive)
            return contentLength <= 64 * 1024
        }

        val rawRelPath = request.headers["x-relative-path"]?.let { decodeHeaderValue(it) }
        val safeRelPath = sanitizeRelativeSubDir(rawRelPath)
        if (safeRelPath == null) {
            if (contentLength <= 64 * 1024) drainExact(input, contentLength)
            writeJsonError(output, 400, "Bad Request", "Invalid X-Relative-Path (path traversal rejected)", keepAlive = contentLength <= 64 * 1024 && keepAlive)
            return contentLength <= 64 * 1024
        }

        val mimeType = request.headers["content-type"]
            ?.substringBefore(';')
            ?.trim()
            ?.takeIf { it.startsWith("audio/") }
            ?: guessMimeType(safeFileName)

        val limitedStream = BoundedInputStream(input, contentLength)
        val result = dataSource.saveUploadedTrack(
            fileName = safeFileName,
            relativeSubDir = safeRelPath,
            mimeType = mimeType,
            contentLength = contentLength,
            bodyStream = limitedStream
        )

        // Ensure socket stays synchronized only if exact body bytes were consumed
        val streamConsumed = limitedStream.remaining == 0L
        if (result.success) {
            val json = buildJsonObject {
                put("status", "ok")
                put("fileName", safeFileName)
                put("savedPath", result.savedPath ?: safeRelPath)
                put("bytesReceived", contentLength)
            }
            writeJsonResponse(output, 201, "Created", json, keepAlive && streamConsumed)
        } else {
            writeJsonError(
                output,
                500,
                "Internal Server Error",
                result.error ?: "Failed to save uploaded track",
                keepAlive = false
            )
            return false
        }
        return streamConsumed
    }

    // ── HTTP Parsing & Response Helpers ──────────────────────────────────────

    private data class HttpRequestHead(
        val method: String,
        val path: String,
        val queryParams: Map<String, String>,
        val httpVersion: String,
        val headers: Map<String, String>
    ) {
        val contentLength: Long
            get() = headers["content-length"]?.toLongOrNull() ?: 0L
    }

    private fun readHttpRequestHead(input: InputStream): HttpRequestHead? {
        val requestLine = readAsciiLine(input) ?: return null
        if (requestLine.isEmpty()) return null
        val parts = requestLine.split(' ')
        if (parts.size < 3) return null

        val method = parts[0].uppercase(Locale.US)
        val rawTarget = parts[1]
        val httpVersion = parts[2].uppercase(Locale.US)

        val qIdx = rawTarget.indexOf('?')
        val path = if (qIdx >= 0) rawTarget.substring(0, qIdx) else rawTarget
        val queryParams = if (qIdx >= 0 && qIdx + 1 < rawTarget.length) {
            parseQueryString(rawTarget.substring(qIdx + 1))
        } else {
            emptyMap()
        }

        val headers = HashMap<String, String>()
        var headerCount = 0
        while (headerCount < 100) {
            val line = readAsciiLine(input) ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                val key = line.substring(0, colon).trim().lowercase(Locale.US)
                val value = line.substring(colon + 1).trim()
                headers[key] = value
            }
            headerCount++
        }

        return HttpRequestHead(method, path, queryParams, httpVersion, headers)
    }

    private fun readAsciiLine(input: InputStream): String? {
        val baos = ByteArrayOutputStream(128)
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (baos.size() == 0) null else baos.toString("UTF-8")
            }
            if (b == '\n'.code) {
                val bytes = baos.toByteArray()
                val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, Charsets.UTF_8)
            }
            if (baos.size() < MAX_HEADER_LINE_BYTES) {
                baos.write(b)
            }
            prev = b
        }
    }

    private fun shouldKeepAlive(request: HttpRequestHead): Boolean {
        val conn = request.headers["connection"]?.lowercase(Locale.US)
        return when {
            conn == "close" -> false
            conn == "keep-alive" -> true
            else -> request.httpVersion == "HTTP/1.1"
        }
    }

    private fun extractBearerToken(request: HttpRequestHead): String? {
        val auth = request.headers["authorization"]
        if (auth != null && auth.startsWith("Bearer ", ignoreCase = true)) {
            return auth.substring(7).trim().takeIf { it.isNotEmpty() }
        }
        return request.queryParams["token"]?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun writeJsonResponse(
        output: OutputStream,
        statusCode: Int,
        reason: String,
        json: JsonObject,
        keepAlive: Boolean,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val body = json.toString().toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 ").append(statusCode).append(' ').append(reason).append("\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ").append(body.size).append("\r\n")
            extraHeaders.forEach { (k, v) -> append(k).append(": ").append(v).append("\r\n") }
            append(commonHeaders(keepAlive))
            append("\r\n")
        }
        output.write(headers.toByteArray(Charsets.US_ASCII))
        output.write(body)
    }

    private fun writeJsonError(
        output: OutputStream,
        statusCode: Int,
        reason: String,
        message: String,
        keepAlive: Boolean
    ) {
        writeJsonResponse(
            output,
            statusCode,
            reason,
            buildJsonObject { put("error", message) },
            keepAlive
        )
    }

    private fun writeBinaryResponse(
        output: OutputStream,
        bytes: ByteArray,
        contentType: String,
        extraHeaders: Map<String, String>,
        headOnly: Boolean,
        keepAlive: Boolean
    ) {
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(bytes.size).append("\r\n")
            extraHeaders.forEach { (k, v) -> append(k).append(": ").append(v).append("\r\n") }
            append(commonHeaders(keepAlive))
            append("\r\n")
        }
        output.write(headers.toByteArray(Charsets.US_ASCII))
        if (!headOnly) {
            output.write(bytes)
        }
    }

    private fun writeEmptyResponse(
        output: OutputStream,
        statusCode: Int,
        reason: String,
        keepAlive: Boolean
    ) {
        val headers = buildString {
            append("HTTP/1.1 ").append(statusCode).append(' ').append(reason).append("\r\n")
            append("Content-Length: 0\r\n")
            append(commonHeaders(keepAlive))
            append("\r\n")
        }
        output.write(headers.toByteArray(Charsets.US_ASCII))
    }

    private fun commonHeaders(keepAlive: Boolean): String = buildString {
        append("Access-Control-Allow-Origin: *\r\n")
        append("Access-Control-Allow-Methods: GET, POST, HEAD, OPTIONS\r\n")
        append("Access-Control-Allow-Headers: Authorization, Content-Type, Range, X-Filename, X-Relative-Path\r\n")
        append("Access-Control-Expose-Headers: Content-Range, Content-Length, Accept-Ranges, Content-Disposition\r\n")
        append("Connection: ").append(if (keepAlive) "keep-alive" else "close").append("\r\n")
    }

    // ── Auth & Rate Limit Helpers ────────────────────────────────────────────

    private fun isRateLimited(ip: String): Boolean {
        val now = System.currentTimeMillis()
        val list = pairFailuresByIp[ip] ?: return false
        synchronized(list) {
            list.removeAll { now - it > PAIR_WINDOW_MS }
            return list.size >= MAX_PAIR_FAILURES_PER_WINDOW
        }
    }

    private fun recordPairFailure(ip: String) {
        val now = System.currentTimeMillis()
        val list = pairFailuresByIp.getOrPut(ip) { mutableListOf() }
        synchronized(list) {
            list.removeAll { now - it > PAIR_WINDOW_MS }
            list.add(now)
        }
    }

    private fun generatePin(): String =
        String.format(Locale.US, "%06d", secureRandom.nextInt(1_000_000))

    private fun generateTokenHex(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }

    // ── Stream & Utility Helpers ─────────────────────────────────────────────

    private fun readExactBytes(input: InputStream, count: Int): ByteArray {
        val out = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = input.read(out, offset, count - offset)
            if (read <= 0) throw EOFException("Unexpected EOF reading body")
            offset += read
        }
        return out
    }

    private fun drainExact(input: InputStream, count: Long) {
        var remaining = count
        val buf = ByteArray(4096)
        while (remaining > 0L) {
            val read = input.read(buf, 0, minOf(remaining, buf.size.toLong()).toInt())
            if (read <= 0) break
            remaining -= read
        }
    }

    private fun skipFully(stream: InputStream, bytesToSkip: Long): Long {
        var remaining = bytesToSkip
        val skipBuf = ByteArray(16 * 1024)
        while (remaining > 0L) {
            val skipped = stream.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val read = stream.read(skipBuf, 0, minOf(remaining, skipBuf.size.toLong()).toInt())
                if (read <= 0) break
                remaining -= read
            }
        }
        return bytesToSkip - remaining
    }

    private class BoundedInputStream(
        private val delegate: InputStream,
        limit: Long
    ) : InputStream() {
        var remaining: Long = limit
            private set

        override fun read(): Int {
            if (remaining <= 0L) return -1
            val b = delegate.read()
            if (b != -1) remaining--
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0L) return -1
            val allowed = minOf(len.toLong(), remaining).toInt()
            val read = delegate.read(b, off, allowed)
            if (read > 0) remaining -= read
            return read
        }
    }

    companion object {
        const val STREAM_CHUNK_BYTES = 128 * 1024
        private const val SOCKET_IDLE_TIMEOUT_MS = 30_000
        private const val MAX_HEADER_LINE_BYTES = 8 * 1024
        private const val PAIR_WINDOW_MS = 60_000L
        private const val MAX_PAIR_FAILURES_PER_WINDOW = 5

        /**
         * Parses an RFC 7233 single byte range (`bytes=start-end`, `bytes=start-`, `bytes=-suffix`).
         * Returns inclusive `(start, end)` pair or `null` if invalid/unsatisfiable.
         */
        fun parseByteRange(rangeHeader: String, totalLength: Long): Pair<Long, Long>? {
            if (totalLength <= 0L) return null
            val trimmed = rangeHeader.trim()
            if (!trimmed.startsWith("bytes=", ignoreCase = true)) return null
            val spec = trimmed.substring(6).substringBefore(',').trim()
            val dash = spec.indexOf('-')
            if (dash < 0) return null

            val startStr = spec.substring(0, dash).trim()
            val endStr = spec.substring(dash + 1).trim()

            return if (startStr.isEmpty()) {
                val suffix = endStr.toLongOrNull() ?: return null
                if (suffix <= 0L) return null
                val start = (totalLength - suffix).coerceAtLeast(0L)
                start to (totalLength - 1L)
            } else {
                val start = startStr.toLongOrNull() ?: return null
                if (start < 0L || start >= totalLength) return null
                val end = if (endStr.isEmpty()) {
                    totalLength - 1L
                } else {
                    val parsedEnd = endStr.toLongOrNull() ?: return null
                    if (parsedEnd < start) return null
                    parsedEnd.coerceAtMost(totalLength - 1L)
                }
                start to end
            }
        }

        /** Sanitizes an upload filename, rejecting path separators and control chars. */
        fun sanitizeFilename(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            if (trimmed.contains('/') || trimmed.contains('\\') || trimmed.contains("..") || trimmed.contains('\u0000')) {
                return null
            }
            val cleaned = trimmed.replace(Regex("[\\r\\n\"<>|:*?]"), "_").trim()
            if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") return null
            return cleaned.take(180)
        }

        /**
         * Validates and normalizes `X-Relative-Path` to a safe subdirectory under `Music/`.
         * Rejects `..`, backslashes escaping root, or absolute paths.
         */
        fun sanitizeRelativeSubDir(raw: String?): String? {
            if (raw.isNullOrBlank()) return "Music/Noma"
            val normalized = raw.trim().replace('\\', '/')
            if (normalized.startsWith("/") || normalized.contains(':')) return null
            val segments = normalized.split('/').filter { it.isNotEmpty() }
            if (segments.isEmpty()) return "Music/Noma"
            if (segments.any { it == "." || it == ".." || it.contains('\u0000') }) return null

            val cleanSegments = segments.map { it.replace(Regex("[\\r\\n\"<>|:*?]"), "_").trim() }
            if (cleanSegments.any { it.isEmpty() }) return null

            return if (cleanSegments.first().equals("Music", ignoreCase = true)) {
                "Music/" + cleanSegments.drop(1).joinToString("/").ifEmpty { "Noma" }
            } else {
                "Music/" + cleanSegments.joinToString("/")
            }
        }

        fun guessMimeType(fileNameOrCodec: String?): String {
            val lower = fileNameOrCodec?.lowercase(Locale.US).orEmpty()
            return when {
                lower.endsWith(".flac") || lower == "flac" -> "audio/flac"
                lower.endsWith(".wav") || lower == "wav" -> "audio/wav"
                lower.endsWith(".mp3") || lower == "mp3" -> "audio/mpeg"
                lower.endsWith(".m4a") || lower.endsWith(".aac") || lower == "aac" || lower == "alac" -> "audio/mp4"
                lower.endsWith(".ogg") || lower == "ogg" -> "audio/ogg"
                lower.endsWith(".opus") || lower == "opus" -> "audio/opus"
                else -> "application/octet-stream"
            }
        }

        private fun parseQueryString(query: String): Map<String, String> {
            val map = HashMap<String, String>()
            query.split('&').forEach { pair ->
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val k = decodePathSegment(pair.substring(0, eq))
                    val v = decodePathSegment(pair.substring(eq + 1))
                    map[k] = v
                }
            }
            return map
        }

        private fun decodePathSegment(value: String): String =
            runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

        private fun decodeHeaderValue(value: String): String =
            runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
    }
}
