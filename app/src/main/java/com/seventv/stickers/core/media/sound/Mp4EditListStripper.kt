package com.seventv.stickers.core.media.sound

import java.io.ByteArrayOutputStream

/**
 * Pure-Kotlin ISO BMFF (MP4/M4A) box inspector and edit-list stripper.
 *
 * WhatsApp for Android rejects `.m4a` sticker sounds that contain any `moov/trak/edts`
 * edit-list box. This utility detects and strips `edts` boxes while preserving valid
 * container sizes and `stco`/`co64` chunk offsets.
 */
object Mp4EditListStripper {

    private data class BoxBounds(
        val boxStart: Int,
        val payloadStart: Int,
        val boxEnd: Int,
        val type: String
    )

    fun isMp4Container(bytes: ByteArray): Boolean {
        return bytes.size >= 12 && startsWithAscii(bytes, 4, "ftyp")
    }

    /**
     * Reads the maximum track/movie duration in milliseconds from `moov/mvhd` and `moov/trak/mdia/mdhd`,
     * or returns `-1L` if no valid duration box is found.
     */
    fun readDurationMs(bytes: ByteArray): Long {
        val moov = findBox(bytes, 0, bytes.size, "moov") ?: return -1L
        var maxDurationMs = -1L

        findBox(bytes, moov.payloadStart, moov.boxEnd, "mvhd")?.let { mvhd ->
            val d = readHeaderDurationMs(bytes, mvhd.payloadStart, mvhd.boxEnd, isMvhd = true)
            if (d > maxDurationMs) maxDurationMs = d
        }

        var offset = moov.payloadStart
        while (offset < moov.boxEnd) {
            val child = readBoxAt(bytes, offset, moov.boxEnd) ?: break
            if (child.type == "trak") {
                val mdia = findBox(bytes, child.payloadStart, child.boxEnd, "mdia")
                val mdhd = mdia?.let { findBox(bytes, it.payloadStart, it.boxEnd, "mdhd") }
                if (mdhd != null) {
                    val d = readHeaderDurationMs(bytes, mdhd.payloadStart, mdhd.boxEnd, isMvhd = false)
                    if (d > maxDurationMs) maxDurationMs = d
                }
            }
            offset = child.boxEnd
        }
        return maxDurationMs
    }

    private fun readHeaderDurationMs(bytes: ByteArray, start: Int, end: Int, isMvhd: Boolean): Long {
        if (start + 4 > end) return -1L
        val version = bytes[start].toInt() and 0xFF
        val timescaleOffset: Int
        val durationOffset: Int
        val durationBytes: Int
        if (version == 0) {
            // version+flags (4) + creation (4) + modification (4) = 12
            timescaleOffset = start + 12
            durationOffset = start + 16
            durationBytes = 4
        } else if (version == 1) {
            // version+flags (4) + creation (8) + modification (8) = 20
            timescaleOffset = start + 20
            durationOffset = start + 24
            durationBytes = 8
        } else {
            return -1L
        }
        if (durationOffset + durationBytes > end) return -1L
        val timescale = readUInt32(bytes, timescaleOffset)
        if (timescale <= 0L) return -1L
        val duration = if (durationBytes == 8) {
            readUInt64(bytes, durationOffset)
        } else {
            readUInt32(bytes, durationOffset)
        }
        if (duration == 0xFFFFFFFFL && durationBytes == 4) return -1L
        return (duration * 1000L) / timescale
    }

    fun hasEditList(bytes: ByteArray): Boolean {
        val moov = findBox(bytes, 0, bytes.size, "moov") ?: return false
        var offset = moov.payloadStart
        while (offset < moov.boxEnd) {
            val child = readBoxAt(bytes, offset, moov.boxEnd) ?: return false
            if (child.type == "trak" && findBox(bytes, child.payloadStart, child.boxEnd, "edts") != null) {
                return true
            }
            offset = child.boxEnd
        }
        return false
    }

    fun needsWhatsAppM4aNormalization(bytes: ByteArray): Boolean {
        if (!isMp4Container(bytes)) return false
        val ftyp = readBoxAt(bytes, 0, bytes.size) ?: return false
        if (ftyp.type != "ftyp" || ftyp.payloadStart + 4 > ftyp.boxEnd || !startsWithAscii(bytes, ftyp.payloadStart, "M4A ")) {
            return true
        }
        var offset = 0
        var hasMoovMeta = false
        var hasCo64 = false
        var hasWideMdat = false
        while (offset < bytes.size) {
            val box = readBoxAt(bytes, offset, bytes.size) ?: break
            when (box.type) {
                "free", "wide", "skip" -> return true
                "mdat" -> if (box.payloadStart - box.boxStart != 8) hasWideMdat = true
                "moov" -> {
                    if (findBox(bytes, box.payloadStart, box.boxEnd, "meta") != null) hasMoovMeta = true
                    if (containsBoxRecursive(bytes, box.payloadStart, box.boxEnd, "co64")) hasCo64 = true
                }
            }
            offset = box.boxEnd
        }
        return hasMoovMeta || hasCo64 || hasWideMdat || hasEditList(bytes)
    }

    /**
     * Normalizes an AAC `.m4a` produced by Android [android.media.MediaMuxer] into the canonical
     * iTunes `M4A ` layout accepted by WhatsApp's Sound Sticker validator:
     * - Canonical `M4A ` `ftyp` header (`M4A ` / `isom` / `iso2`)
     * - Fast-start `moov` placed before `mdat`, with `free` padding omitted
     * - Strips `moov/meta` (Android QuickTime `mdta` metadata) and `moov/trak/edts` edit lists
     * - Converts 64-bit `co64` chunk offsets into 32-bit `stco` offsets and 64-bit `mdat` headers into 32-bit headers
     */
    fun normalizeForWhatsAppM4a(bytes: ByteArray): ByteArray {
        if (!isMp4Container(bytes)) return bytes
        val moov = findBox(bytes, 0, bytes.size, "moov") ?: return bytes
        val mdat = findBox(bytes, 0, bytes.size, "mdat") ?: return stripEditLists(bytes)

        val mdatPayloadSize = mdat.boxEnd - mdat.payloadStart
        if (mdatPayloadSize < 0 || mdatPayloadSize.toLong() + 8L > 0xFFFFFFFFL) {
            return stripEditLists(bytes)
        }

        val canonicalFtyp = buildCanonicalM4aFtyp()
        val extraTopBoxes = collectExtraTopLevelBoxes(bytes)
        val draftMoov = rebuildNormalizedMoov(
            bytes = bytes,
            moov = moov,
            oldMdatPayloadStart = mdat.payloadStart.toLong(),
            oldMdatEnd = mdat.boxEnd.toLong(),
            chunkDelta = 0L
        ) ?: return stripEditLists(bytes)

        val newMdatPayloadStart = canonicalFtyp.size.toLong() + draftMoov.size.toLong() + 8L
        val chunkDelta = newMdatPayloadStart - mdat.payloadStart.toLong()
        val finalMoov = rebuildNormalizedMoov(
            bytes = bytes,
            moov = moov,
            oldMdatPayloadStart = mdat.payloadStart.toLong(),
            oldMdatEnd = mdat.boxEnd.toLong(),
            chunkDelta = chunkDelta
        ) ?: return stripEditLists(bytes)

        val mdatHeader = ByteArray(8)
        writeUInt32(mdatHeader, 0, 8L + mdatPayloadSize.toLong())
        writeAscii(mdatHeader, 4, "mdat")

        val extraSize = extraTopBoxes.sumOf { it.boxEnd - it.boxStart }
        val out = ByteArrayOutputStream(canonicalFtyp.size + finalMoov.size + 8 + mdatPayloadSize + extraSize)
        out.write(canonicalFtyp)
        out.write(finalMoov)
        out.write(mdatHeader)
        out.write(bytes, mdat.payloadStart, mdatPayloadSize)
        for (extra in extraTopBoxes) {
            out.write(bytes, extra.boxStart, extra.boxEnd - extra.boxStart)
        }
        return out.toByteArray()
    }

    private fun buildCanonicalM4aFtyp(): ByteArray {
        val payload = ByteArray(20)
        writeAscii(payload, 0, "M4A ")
        writeUInt32(payload, 4, 512L)
        writeAscii(payload, 8, "M4A ")
        writeAscii(payload, 12, "isom")
        writeAscii(payload, 16, "iso2")
        return wrapBox("ftyp", payload)
    }

    private fun collectExtraTopLevelBoxes(bytes: ByteArray): List<BoxBounds> {
        val extras = mutableListOf<BoxBounds>()
        var offset = 0
        while (offset < bytes.size) {
            val box = readBoxAt(bytes, offset, bytes.size) ?: break
            if (box.type !in TOP_LEVEL_KNOWN_TYPES) {
                extras.add(box)
            }
            offset = box.boxEnd
        }
        return extras
    }

    private fun containsBoxRecursive(bytes: ByteArray, start: Int, end: Int, targetType: String): Boolean {
        var offset = start
        while (offset < end) {
            val box = readBoxAt(bytes, offset, end) ?: return false
            if (box.type == targetType) return true
            if (box.type in CONTAINER_TYPES && containsBoxRecursive(bytes, box.payloadStart, box.boxEnd, targetType)) {
                return true
            }
            offset = box.boxEnd
        }
        return false
    }

    private fun rebuildNormalizedMoov(
        bytes: ByteArray,
        moov: BoxBounds,
        oldMdatPayloadStart: Long,
        oldMdatEnd: Long,
        chunkDelta: Long
    ): ByteArray? {
        val payload = rebuildNormalizedContainerPayload(
            bytes = bytes,
            start = moov.payloadStart,
            end = moov.boxEnd,
            parentType = "moov",
            oldMdatPayloadStart = oldMdatPayloadStart,
            oldMdatEnd = oldMdatEnd,
            chunkDelta = chunkDelta
        ) ?: return null
        return wrapBox("moov", payload)
    }

    private fun rebuildNormalizedContainerPayload(
        bytes: ByteArray,
        start: Int,
        end: Int,
        parentType: String,
        oldMdatPayloadStart: Long,
        oldMdatEnd: Long,
        chunkDelta: Long
    ): ByteArray? {
        val out = ByteArrayOutputStream()
        var offset = start
        while (offset < end) {
            val child = readBoxAt(bytes, offset, end) ?: return null
            when {
                parentType == "moov" && child.type == "meta" -> Unit
                parentType == "trak" && child.type == "edts" -> Unit
                child.type == "co64" -> {
                    val converted = convertCo64ToStco(bytes, child, oldMdatPayloadStart, oldMdatEnd, chunkDelta)
                        ?: return null
                    out.write(converted)
                }
                child.type == "stco" -> {
                    val updated = adjustStcoCopy(bytes, child, oldMdatPayloadStart, oldMdatEnd, chunkDelta)
                    out.write(updated)
                }
                child.type in CONTAINER_TYPES -> {
                    val inner = rebuildNormalizedContainerPayload(
                        bytes = bytes,
                        start = child.payloadStart,
                        end = child.boxEnd,
                        parentType = child.type,
                        oldMdatPayloadStart = oldMdatPayloadStart,
                        oldMdatEnd = oldMdatEnd,
                        chunkDelta = chunkDelta
                    ) ?: return null
                    out.write(wrapBox(child.type, inner))
                }
                else -> out.write(bytes, child.boxStart, child.boxEnd - child.boxStart)
            }
            offset = child.boxEnd
        }
        return out.toByteArray()
    }

    private fun convertCo64ToStco(
        bytes: ByteArray,
        co64: BoxBounds,
        oldMdatPayloadStart: Long,
        oldMdatEnd: Long,
        chunkDelta: Long
    ): ByteArray? {
        val payloadStart = co64.payloadStart
        if (payloadStart + 8 > co64.boxEnd) return null
        val entryCount = readUInt32(bytes, payloadStart + 4)
        if (entryCount > (co64.boxEnd - (payloadStart + 8)) / 8L) return null
        val count = entryCount.toInt()
        val stcoPayload = ByteArray(8 + count * 4)
        System.arraycopy(bytes, payloadStart, stcoPayload, 0, 8)
        for (i in 0 until count) {
            val origOffset = readUInt64(bytes, payloadStart + 8 + i * 8)
            val newOffset = if (origOffset in oldMdatPayloadStart..oldMdatEnd) {
                origOffset + chunkDelta
            } else {
                origOffset
            }
            if (newOffset < 0L || newOffset > 0xFFFFFFFFL) return null
            writeUInt32(stcoPayload, 8 + i * 4, newOffset)
        }
        return wrapBox("stco", stcoPayload)
    }

    private fun adjustStcoCopy(
        bytes: ByteArray,
        stco: BoxBounds,
        oldMdatPayloadStart: Long,
        oldMdatEnd: Long,
        chunkDelta: Long
    ): ByteArray {
        val payloadLen = stco.boxEnd - stco.payloadStart
        val copy = ByteArray(payloadLen)
        System.arraycopy(bytes, stco.payloadStart, copy, 0, payloadLen)
        if (chunkDelta != 0L && payloadLen >= 8) {
            val entryCount = readUInt32(copy, 4).coerceAtMost(((payloadLen - 8) / 4).toLong()).toInt()
            for (i in 0 until entryCount) {
                val entryOffset = 8 + i * 4
                val origOffset = readUInt32(copy, entryOffset)
                if (origOffset in oldMdatPayloadStart..oldMdatEnd) {
                    writeUInt32(copy, entryOffset, (origOffset + chunkDelta).coerceAtLeast(0L))
                }
            }
        }
        return wrapBox("stco", copy)
    }

    private fun wrapBox(type: String, payload: ByteArray): ByteArray {
        val box = ByteArray(8 + payload.size)
        writeUInt32(box, 0, box.size.toLong())
        writeAscii(box, 4, type)
        System.arraycopy(payload, 0, box, 8, payload.size)
        return box
    }

    fun stripEditLists(bytes: ByteArray): ByteArray {
        val moov = findBox(bytes, 0, bytes.size, "moov") ?: return bytes
        if (!hasEditList(bytes)) return bytes

        val mdat = findBox(bytes, 0, bytes.size, "mdat")

        val rebuiltMoovPayload = ByteArrayOutputStream()
        var offset = moov.payloadStart
        while (offset < moov.boxEnd) {
            val child = readBoxAt(bytes, offset, moov.boxEnd) ?: return bytes
            if (child.type == "trak") {
                val strippedTrak = stripEdtsFromTrak(bytes, child)
                rebuiltMoovPayload.write(strippedTrak)
            } else {
                rebuiltMoovPayload.write(bytes, child.boxStart, child.boxEnd - child.boxStart)
            }
            offset = child.boxEnd
        }

        val moovPayloadBytes = rebuiltMoovPayload.toByteArray()
        val newMoovSize = 8 + moovPayloadBytes.size
        val newMoov = ByteArray(newMoovSize)
        writeUInt32(newMoov, 0, newMoovSize.toLong())
        writeAscii(newMoov, 4, "moov")
        System.arraycopy(moovPayloadBytes, 0, newMoov, 8, moovPayloadBytes.size)

        val originalMoovSize = moov.boxEnd - moov.boxStart
        val removedBytes = originalMoovSize - newMoovSize
        if (removedBytes > 0 && mdat != null && moov.boxStart < mdat.boxStart) {
            adjustChunkOffsetsInMoov(newMoov, mdat.boxStart, -removedBytes)
        }

        val out = ByteArrayOutputStream(bytes.size - removedBytes)
        out.write(bytes, 0, moov.boxStart)
        out.write(newMoov)
        if (moov.boxEnd < bytes.size) {
            out.write(bytes, moov.boxEnd, bytes.size - moov.boxEnd)
        }
        return out.toByteArray()
    }

    private fun stripEdtsFromTrak(bytes: ByteArray, trak: BoxBounds): ByteArray {
        val payloadOut = ByteArrayOutputStream()
        var offset = trak.payloadStart
        while (offset < trak.boxEnd) {
            val child = readBoxAt(bytes, offset, trak.boxEnd) ?: break
            if (child.type != "edts") {
                payloadOut.write(bytes, child.boxStart, child.boxEnd - child.boxStart)
            }
            offset = child.boxEnd
        }
        val payload = payloadOut.toByteArray()
        val newTrak = ByteArray(8 + payload.size)
        writeUInt32(newTrak, 0, newTrak.size.toLong())
        writeAscii(newTrak, 4, "trak")
        System.arraycopy(payload, 0, newTrak, 8, payload.size)
        return newTrak
    }

    private fun adjustChunkOffsetsInMoov(moovBytes: ByteArray, thresholdOffset: Int, delta: Int) {
        val moov = readBoxAt(moovBytes, 0, moovBytes.size) ?: return
        var offset = moov.payloadStart
        while (offset < moov.boxEnd) {
            val child = readBoxAt(moovBytes, offset, moov.boxEnd) ?: return
            if (child.type == "trak") {
                adjustChunkOffsetsRecursive(moovBytes, child.payloadStart, child.boxEnd, thresholdOffset, delta)
            }
            offset = child.boxEnd
        }
    }

    private fun adjustChunkOffsetsRecursive(
        bytes: ByteArray,
        start: Int,
        end: Int,
        thresholdOffset: Int,
        delta: Int
    ) {
        var offset = start
        while (offset < end) {
            val child = readBoxAt(bytes, offset, end) ?: return
            when (child.type) {
                "mdia", "minf", "stbl" -> {
                    adjustChunkOffsetsRecursive(bytes, child.payloadStart, child.boxEnd, thresholdOffset, delta)
                }
                "stco" -> {
                    val countOffset = child.payloadStart + 4
                    if (countOffset + 4 <= child.boxEnd) {
                        val entryCount = readUInt32(bytes, countOffset).toInt()
                        var entryOffset = countOffset + 4
                        for (i in 0 until entryCount) {
                            if (entryOffset + 4 > child.boxEnd) break
                            val chunkOffset = readUInt32(bytes, entryOffset)
                            if (chunkOffset >= thresholdOffset.toLong()) {
                                writeUInt32(bytes, entryOffset, (chunkOffset + delta).coerceAtLeast(0L))
                            }
                            entryOffset += 4
                        }
                    }
                }
                "co64" -> {
                    val countOffset = child.payloadStart + 4
                    if (countOffset + 4 <= child.boxEnd) {
                        val entryCount = readUInt32(bytes, countOffset).toInt()
                        var entryOffset = countOffset + 4
                        for (i in 0 until entryCount) {
                            if (entryOffset + 8 > child.boxEnd) break
                            val chunkOffset = readUInt64(bytes, entryOffset)
                            if (chunkOffset >= thresholdOffset.toLong()) {
                                writeUInt64(bytes, entryOffset, (chunkOffset + delta).coerceAtLeast(0L))
                            }
                            entryOffset += 8
                        }
                    }
                }
            }
            offset = child.boxEnd
        }
    }

    private fun findBox(bytes: ByteArray, start: Int, end: Int, targetType: String): BoxBounds? {
        var offset = start
        while (offset < end) {
            val box = readBoxAt(bytes, offset, end) ?: return null
            if (box.type == targetType) return box
            offset = box.boxEnd
        }
        return null
    }

    private fun readBoxAt(bytes: ByteArray, offset: Int, limit: Int): BoxBounds? {
        if (offset + 8 > limit) return null
        var size = readUInt32(bytes, offset)
        var headerSize = 8
        if (size == 1L) {
            if (offset + 16 > limit) return null
            size = readUInt64(bytes, offset + 8)
            headerSize = 16
        } else if (size == 0L) {
            size = (limit - offset).toLong()
        }
        if (size < headerSize || offset + size > limit) return null
        val type = String(bytes, offset + 4, 4, Charsets.US_ASCII)
        return BoxBounds(
            boxStart = offset,
            payloadStart = offset + headerSize,
            boxEnd = offset + size.toInt(),
            type = type
        )
    }

    private fun readUInt32(bytes: ByteArray, offset: Int): Long {
        return ((bytes[offset].toLong() and 0xFFL) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 8) or
            (bytes[offset + 3].toLong() and 0xFFL)
    }

    private fun readUInt64(bytes: ByteArray, offset: Int): Long {
        return (readUInt32(bytes, offset) shl 32) or readUInt32(bytes, offset + 4)
    }

    private fun writeUInt32(bytes: ByteArray, offset: Int, value: Long) {
        bytes[offset] = ((value ushr 24) and 0xFF).toByte()
        bytes[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        bytes[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        bytes[offset + 3] = (value and 0xFF).toByte()
    }

    private fun writeUInt64(bytes: ByteArray, offset: Int, value: Long) {
        writeUInt32(bytes, offset, value ushr 32)
        writeUInt32(bytes, offset + 4, value and 0xFFFFFFFFL)
    }

    private fun writeAscii(bytes: ByteArray, offset: Int, ascii: String) {
        for (i in ascii.indices) {
            bytes[offset + i] = ascii[i].code.toByte()
        }
    }

    private fun startsWithAscii(bytes: ByteArray, offset: Int, ascii: String): Boolean {
        if (offset + ascii.length > bytes.size) return false
        for (i in ascii.indices) {
            if (bytes[offset + i] != ascii[i].code.toByte()) return false
        }
        return true
    }

    private val CONTAINER_TYPES = setOf("trak", "mdia", "minf", "stbl", "dinf", "udta")
    private val TOP_LEVEL_KNOWN_TYPES = setOf("ftyp", "moov", "mdat", "free", "wide", "skip")
}
