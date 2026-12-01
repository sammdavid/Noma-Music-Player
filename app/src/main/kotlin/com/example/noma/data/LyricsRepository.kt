package com.example.noma.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

data class LyricLine(
    val timeMs: Long?,
    val text: String
)

data class ParsedLyrics(
    val lines: List<LyricLine>,
    val isSynced: Boolean
)

object LyricsRepository {

    private val LRC_TAG_REGEX = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    private val ENHANCED_TAG_REGEX = Regex("<\\d{1,2}:\\d{2}(?:[.:]\\d{1,3})?>")
    private val VOCALIST_PREFIX_REGEX = Regex("^(?:v\\d+|bg)\\s*:\\s*", RegexOption.IGNORE_CASE)
    private val META_TAG_REGEX = Regex("^\\[(ar|ti|al|by|offset|re|ve|length):.*]$", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("\\s{2,}")

    private data class CachedLyrics(val parsed: ParsedLyrics?)

    private const val MAX_LYRICS_CACHE = 64
    private val lyricsCache = object : LinkedHashMap<Long, CachedLyrics>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, CachedLyrics>?): Boolean {
            return size > MAX_LYRICS_CACHE
        }
    }

    fun invalidate(songId: Long) {
        synchronized(lyricsCache) { lyricsCache.remove(songId) }
    }

    suspend fun loadLyrics(context: Context, song: Song): ParsedLyrics? {
        synchronized(lyricsCache) {
            lyricsCache[song.id]?.let { return it.parsed }
        }
        val parsed = withContext(Dispatchers.IO) {
            val raw = extractEmbeddedLyrics(context, song.uri) ?: return@withContext null
            parseLyrics(raw)
        }
        synchronized(lyricsCache) {
            lyricsCache[song.id] = CachedLyrics(parsed)
        }
        return parsed
    }

    private fun cleanLyricText(rawText: String): String {
        return rawText
            .replace(ENHANCED_TAG_REGEX, "")
            .trim()
            .replace(VOCALIST_PREFIX_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    fun parseLyrics(raw: String): ParsedLyrics? {
        val normalized = raw
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
        if (normalized.isEmpty()) return null

        val syncedLines = mutableListOf<LyricLine>()
        val plainLines = mutableListOf<LyricLine>()
        var hasTimestamps = false

        for (rawLine in normalized.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (META_TAG_REGEX.matches(line)) continue

            val matches = LRC_TAG_REGEX.findAll(line).toList()
            if (matches.isNotEmpty()) {
                hasTimestamps = true
                val text = cleanLyricText(line.replace(LRC_TAG_REGEX, ""))
                if (text.isNotEmpty()) {
                    for (m in matches) {
                        val min = m.groupValues[1].toLongOrNull() ?: 0L
                        val sec = m.groupValues[2].toLongOrNull() ?: 0L
                        val fracStr = m.groupValues[3]
                        val ms = when (fracStr.length) {
                            0 -> 0L
                            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                            else -> fracStr.take(3).toLongOrNull() ?: 0L
                        }
                        syncedLines.add(LyricLine(timeMs = min * 60_000L + sec * 1000L + ms, text = text))
                    }
                }
            } else {
                val cleaned = cleanLyricText(line)
                if (cleaned.isNotEmpty()) {
                    plainLines.add(LyricLine(timeMs = null, text = cleaned))
                }
            }
        }

        return when {
            hasTimestamps && syncedLines.isNotEmpty() -> {
                ParsedLyrics(
                    lines = syncedLines.sortedBy { it.timeMs ?: 0L },
                    isSynced = true
                )
            }
            plainLines.isNotEmpty() -> {
                ParsedLyrics(
                    lines = plainLines,
                    isSynced = false
                )
            }
            else -> null
        }
    }

    private fun extractEmbeddedLyrics(context: Context, uri: Uri): String? {
        return runCatching {
            val stream = context.contentResolver.openInputStream(uri)?.buffered(16 * 1024)
                ?: return@runCatching null
            stream.use { input ->
                val magic = ByteArray(12)
                val magicRead = readExact(input, magic, 0, 12)
                if (magicRead < 12) return@runCatching null

                // 1. FLAC ("fLaC"): stream-skip metadata blocks (e.g. PICTURE) & only read VORBIS_COMMENT
                if (magic[0] == 'f'.code.toByte() &&
                    magic[1] == 'L'.code.toByte() &&
                    magic[2] == 'a'.code.toByte() &&
                    magic[3] == 'C'.code.toByte()
                ) {
                    return@runCatching streamFlacVorbisLyrics(magic, input)
                }

                // 2. ID3v2 ("ID3"): only read the exact tag size (clamped to 2 MB)
                if (magic[0] == 'I'.code.toByte() &&
                    magic[1] == 'D'.code.toByte() &&
                    magic[2] == '3'.code.toByte()
                ) {
                    val tagSize = readSynchsafeInt(magic, 6).coerceIn(0, 2 * 1024 * 1024)
                    val fullTag = ByteArray(10 + tagSize)
                    System.arraycopy(magic, 0, fullTag, 0, 12.coerceAtMost(fullTag.size))
                    if (fullTag.size > 12) {
                        val extra = readExact(input, fullTag, 12, fullTag.size - 12)
                        val validLen = 12 + extra
                        return@runCatching parseId3v2Lyrics(fullTag.copyOf(validLen))
                    }
                    return@runCatching parseId3v2Lyrics(fullTag)
                }

                // 3. MP4 / M4A / ALAC ("....ftyp")
                if (magic[4] == 'f'.code.toByte() &&
                    magic[5] == 't'.code.toByte() &&
                    magic[6] == 'y'.code.toByte() &&
                    magic[7] == 'p'.code.toByte()
                ) {
                    val initialBytes = ByteArray(2 * 1024 * 1024)
                    System.arraycopy(magic, 0, initialBytes, 0, 12)
                    val firstRead = readExact(input, initialBytes, 12, initialBytes.size - 12)
                    val headerSlice = initialBytes.copyOf(12 + firstRead)
                    val fromStart = parseMp4Lyrics(headerSlice)
                    if (fromStart != null) return@runCatching fromStart
                }
                null
            }
        }.getOrNull() ?: runCatching {
            // Fallback for MP4 files with trailing moov box > 2 MB
            val fullBytes = context.contentResolver.openInputStream(uri)?.use { input ->
                readUpTo(input, 24 * 1024 * 1024)
            } ?: return@runCatching null
            if (fullBytes.size > 2 * 1024 * 1024 &&
                fullBytes[4] == 'f'.code.toByte() &&
                fullBytes[5] == 't'.code.toByte() &&
                fullBytes[6] == 'y'.code.toByte() &&
                fullBytes[7] == 'p'.code.toByte()
            ) {
                parseMp4Lyrics(fullBytes)
            } else {
                null
            }
        }.getOrNull()
    }

    private fun readExact(input: InputStream, dest: ByteArray, offset: Int, len: Int): Int {
        var total = 0
        while (total < len) {
            val n = input.read(dest, offset + total, len - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    private fun skipFully(input: InputStream, bytesToSkip: Long): Boolean {
        var remaining = bytesToSkip
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                if (input.read() < 0) return false
                remaining--
            }
        }
        return true
    }

    private fun streamFlacVorbisLyrics(magic12: ByteArray, input: InputStream): String? {
        // Bytes 4..7 hold the first metadata block header; 8..11 hold the first 4 bytes of block 0 payload
        val firstHeader = ByteArray(4)
        System.arraycopy(magic12, 4, firstHeader, 0, 4)
        var bufferedFour = ByteArray(4)
        System.arraycopy(magic12, 8, bufferedFour, 0, 4)
        var hasBufferedFour = true

        var headerBuf = firstHeader
        while (true) {
            val header = headerBuf[0].toInt() and 0xFF
            val isLast = (header and 0x80) != 0
            val blockType = header and 0x7F
            val length = ((headerBuf[1].toInt() and 0xFF) shl 16) or
                ((headerBuf[2].toInt() and 0xFF) shl 8) or
                (headerBuf[3].toInt() and 0xFF)

            if (blockType == 4 && length in 8..(2 * 1024 * 1024)) {
                val payload = ByteArray(length)
                var off = 0
                if (hasBufferedFour) {
                    val copy = minOf(4, length)
                    System.arraycopy(bufferedFour, 0, payload, 0, copy)
                    off += copy
                    hasBufferedFour = false
                }
                if (off < length) {
                    val got = readExact(input, payload, off, length - off)
                    if (off + got < length) break
                }
                val parsed = parseVorbisCommentPayload(payload)
                if (parsed != null) return parsed
            } else {
                var toSkip = length.toLong()
                if (hasBufferedFour) {
                    if (toSkip <= 4L) {
                        val unused = (4 - toSkip.toInt())
                        if (unused > 0) {
                            // Next header bytes were inside magic12[8..11]; unlikely for STREAMINFO (34 bytes)
                            if (skipFully(input, (toSkip - 4L).coerceAtLeast(0L)).not()) break
                        }
                        hasBufferedFour = false
                        toSkip = 0L
                    } else {
                        toSkip -= 4L
                        hasBufferedFour = false
                    }
                }
                if (toSkip > 0L && !skipFully(input, toSkip)) break
            }

            if (isLast) break
            val nextHdr = ByteArray(4)
            if (readExact(input, nextHdr, 0, 4) < 4) break
            headerBuf = nextHdr
        }
        return null
    }

    private fun parseVorbisCommentPayload(payload: ByteArray): String? {
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        if (buf.remaining() < 4) return null
        val vendorLen = buf.int
        if (vendorLen < 0 || vendorLen > buf.remaining()) return null
        buf.position(buf.position() + vendorLen)
        if (buf.remaining() < 4) return null
        val count = buf.int
        var unsyncedFallback: String? = null
        for (i in 0 until count) {
            if (buf.remaining() < 4) break
            val len = buf.int
            if (len < 0 || len > buf.remaining()) break
            val strBytes = ByteArray(len)
            buf.get(strBytes)
            val entry = String(strBytes, Charsets.UTF_8)
            val eqIdx = entry.indexOf('=')
            if (eqIdx > 0) {
                val key = entry.substring(0, eqIdx).uppercase()
                val value = entry.substring(eqIdx + 1).trim()
                if (value.isNotEmpty()) {
                    if (key == "LYRICS" || key == "SYNCEDLYRICS") return value
                    if (key == "UNSYNCEDLYRICS" || key == "USLT") unsyncedFallback = value
                }
            }
        }
        return unsyncedFallback
    }

    private fun readUpTo(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(buf.size, maxBytes - total)
            val n = input.read(buf, 0, toRead)
            if (n <= 0) break
            out.write(buf, 0, n)
            total += n
        }
        return out.toByteArray()
    }

    // ── ID3v2 (v2.3 / v2.4) USLT & TXXX Parser ──────────────────────────────
    private fun parseId3v2Lyrics(bytes: ByteArray): String? {
        if (bytes.size < 10) return null
        val versionMajor = bytes[3].toInt() and 0xFF
        val flags = bytes[5].toInt() and 0xFF
        val tagSize = readSynchsafeInt(bytes, 6)
        var pos = 10
        val end = minOf(bytes.size, 10 + tagSize)

        // Skip extended header if present
        if ((flags and 0x40) != 0 && pos + 4 <= end) {
            val extSize = if (versionMajor >= 4) readSynchsafeInt(bytes, pos) else readBigEndianInt(bytes, pos)
            pos += extSize
        }

        var fallback: String? = null
        while (pos + 10 <= end) {
            val frameId = String(bytes, pos, 4, Charsets.ISO_8859_1)
            if (frameId[0] == '\u0000') break
            val frameSize = if (versionMajor >= 4) readSynchsafeInt(bytes, pos + 4) else readBigEndianInt(bytes, pos + 4)
            pos += 10
            if (frameSize <= 0 || pos + frameSize > end) break

            if (frameId == "USLT" && frameSize > 4) {
                val encoding = bytes[pos].toInt() and 0xFF
                // Skip 1 byte encoding + 3 bytes language
                val payloadStart = pos + 4
                val payloadLen = frameSize - 4
                val decoded = decodeId3StringAfterNull(bytes, payloadStart, payloadLen, encoding)
                if (!decoded.isNullOrBlank()) return decoded.trim()
            } else if (frameId == "TXXX" && frameSize > 1) {
                val encoding = bytes[pos].toInt() and 0xFF
                val pair = decodeId3KeyValue(bytes, pos + 1, frameSize - 1, encoding)
                if (pair != null) {
                    val (k, v) = pair
                    if (k.equals("LYRICS", true) || k.equals("UNSYNCEDLYRICS", true) || k.equals("SYNCEDLYRICS", true)) {
                        if (v.isNotBlank()) fallback = v.trim()
                    }
                }
            }

            pos += frameSize
        }
        return fallback
    }

    private fun decodeId3StringAfterNull(bytes: ByteArray, offset: Int, length: Int, encoding: Int): String? {
        val end = offset + length
        val isTwoByte = encoding == 1 || encoding == 2
        var split = offset
        if (isTwoByte) {
            while (split + 1 < end) {
                if (bytes[split] == 0.toByte() && bytes[split + 1] == 0.toByte()) {
                    split += 2
                    break
                }
                split += 2
            }
        } else {
            while (split < end) {
                if (bytes[split] == 0.toByte()) {
                    split += 1
                    break
                }
                split++
            }
        }
        if (split >= end) return null
        return String(bytes, split, end - split, charsetForId3(encoding)).trim('\u0000')
    }

    private fun decodeId3KeyValue(bytes: ByteArray, offset: Int, length: Int, encoding: Int): Pair<String, String>? {
        val end = offset + length
        val isTwoByte = encoding == 1 || encoding == 2
        var nullPos = -1
        var i = offset
        if (isTwoByte) {
            while (i + 1 < end) {
                if (bytes[i] == 0.toByte() && bytes[i + 1] == 0.toByte()) {
                    nullPos = i
                    break
                }
                i += 2
            }
        } else {
            while (i < end) {
                if (bytes[i] == 0.toByte()) {
                    nullPos = i
                    break
                }
                i++
            }
        }
        if (nullPos < 0) return null
        val cs = charsetForId3(encoding)
        val key = String(bytes, offset, nullPos - offset, cs).trim('\u0000')
        val valStart = nullPos + if (isTwoByte) 2 else 1
        if (valStart >= end) return null
        val value = String(bytes, valStart, end - valStart, cs).trim('\u0000')
        return key to value
    }

    private fun charsetForId3(encoding: Int): Charset = when (encoding) {
        1 -> Charsets.UTF_16
        2 -> Charsets.UTF_16BE
        3 -> Charsets.UTF_8
        else -> Charsets.ISO_8859_1
    }

    // ── MP4 / M4A ©lyr Box Parser ────────────────────────────────────────────
    private fun parseMp4Lyrics(bytes: ByteArray): String? {
        return findMp4BoxLyrics(bytes, 0, bytes.size)
    }

    private fun findMp4BoxLyrics(bytes: ByteArray, start: Int, end: Int): String? {
        var pos = start
        while (pos + 8 <= end) {
            val size = readBigEndianInt(bytes, pos)
            val type = String(bytes, pos + 4, 4, Charsets.ISO_8859_1)
            val boxEnd = if (size == 0) end else (pos + size).coerceAtMost(end)
            if (size < 8 || boxEnd <= pos) break

            when (type) {
                "moov", "udta", "ilst" -> {
                    val found = findMp4BoxLyrics(bytes, pos + 8, boxEnd)
                    if (found != null) return found
                }
                "meta" -> {
                    // FullBox: 4 bytes version/flags after 8-byte box header
                    val found = findMp4BoxLyrics(bytes, pos + 12, boxEnd)
                    if (found != null) return found
                }
                "\u00A9lyr" -> {
                    // Inside ©lyr is a 'data' atom (8-byte header + 8-byte type/locale + UTF-8 text)
                    var inner = pos + 8
                    while (inner + 16 <= boxEnd) {
                        val dSize = readBigEndianInt(bytes, inner)
                        val dType = String(bytes, inner + 4, 4, Charsets.ISO_8859_1)
                        val dEnd = (inner + dSize).coerceAtMost(boxEnd)
                        if (dSize < 16 || dEnd <= inner) break
                        if (dType == "data") {
                            return String(bytes, inner + 16, dEnd - (inner + 16), Charsets.UTF_8).trim()
                        }
                        inner = dEnd
                    }
                }
            }
            pos = boxEnd
        }
        return null
    }

    private fun readSynchsafeInt(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0x7F) shl 21) or
            ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
            ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
            (bytes[offset + 3].toInt() and 0x7F)
    }

    private fun readBigEndianInt(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }
}
