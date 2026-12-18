package com.seventv.stickers.core.media.sound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class Mp4EditListStripperTest {

    private fun makeBox(type: String, payload: ByteArray): ByteArray {
        val total = 8 + payload.size
        val out = ByteArray(total)
        out[0] = ((total ushr 24) and 0xFF).toByte()
        out[1] = ((total ushr 16) and 0xFF).toByte()
        out[2] = ((total ushr 8) and 0xFF).toByte()
        out[3] = (total and 0xFF).toByte()
        type.toByteArray(Charsets.US_ASCII).copyInto(out, 4)
        payload.copyInto(out, 8)
        return out
    }

    private fun makeStco(offsets: List<Int>): ByteArray {
        val out = ByteArray(8 + offsets.size * 4)
        // version/flags = 0..3, entry_count = 4..7
        val count = offsets.size
        out[4] = ((count ushr 24) and 0xFF).toByte()
        out[5] = ((count ushr 16) and 0xFF).toByte()
        out[6] = ((count ushr 8) and 0xFF).toByte()
        out[7] = (count and 0xFF).toByte()
        offsets.forEachIndexed { idx, value ->
            val pos = 8 + idx * 4
            out[pos] = ((value ushr 24) and 0xFF).toByte()
            out[pos + 1] = ((value ushr 16) and 0xFF).toByte()
            out[pos + 2] = ((value ushr 8) and 0xFF).toByte()
            out[pos + 3] = (value and 0xFF).toByte()
        }
        return makeBox("stco", out)
    }

    private fun readStcoOffset(mp4: ByteArray): Int {
        val marker = "stco".toByteArray(Charsets.US_ASCII)
        for (i in 0..(mp4.size - 16)) {
            if (mp4[i] == marker[0] && mp4[i + 1] == marker[1] && mp4[i + 2] == marker[2] && mp4[i + 3] == marker[3]) {
                val pos = i + 12
                return ((mp4[pos].toInt() and 0xFF) shl 24) or
                    ((mp4[pos + 1].toInt() and 0xFF) shl 16) or
                    ((mp4[pos + 2].toInt() and 0xFF) shl 8) or
                    (mp4[pos + 3].toInt() and 0xFF)
            }
        }
        return -1
    }

    @Test
    fun stripEditLists_removesEdtsAndPreservesContainerValidityWhenMoovAfterMdat() {
        val ftyp = makeBox("ftyp", "M4A ".toByteArray(Charsets.US_ASCII))
        val mdat = makeBox("mdat", ByteArray(32))
        val edts = makeBox("edts", ByteArray(24))
        val tkhd = makeBox("tkhd", ByteArray(12))
        val mdia = makeBox("mdia", makeBox("minf", makeBox("stbl", makeStco(listOf(ftyp.size + 8)))))
        val trak = makeBox("trak", tkhd + edts + mdia)
        val moov = makeBox("moov", makeBox("mvhd", ByteArray(16)) + trak)

        val mp4 = ByteArrayOutputStream().apply {
            write(ftyp)
            write(mdat)
            write(moov)
        }.toByteArray()

        assertTrue(Mp4EditListStripper.isMp4Container(mp4))
        assertTrue(Mp4EditListStripper.hasEditList(mp4))

        val stripped = Mp4EditListStripper.stripEditLists(mp4)
        assertTrue(Mp4EditListStripper.isMp4Container(stripped))
        assertFalse(Mp4EditListStripper.hasEditList(stripped))
        assertEquals(mp4.size - edts.size, stripped.size)
        // mdat is before moov, so chunk offset must stay untouched
        assertEquals(ftyp.size + 8, readStcoOffset(stripped))
    }

    @Test
    fun stripEditLists_adjustsStcoWhenMoovBeforeMdat() {
        val ftyp = makeBox("ftyp", "M4A ".toByteArray(Charsets.US_ASCII))
        val edts = makeBox("edts", ByteArray(20))
        val tkhd = makeBox("tkhd", ByteArray(12))
        val mvhd = makeBox("mvhd", ByteArray(16))

        // Build placeholder moov to calculate exact original mdat offset
        val placeholderStco = makeStco(listOf(0))
        val placeholderTrak = makeBox("trak", tkhd + edts + makeBox("mdia", makeBox("minf", makeBox("stbl", placeholderStco))))
        val placeholderMoov = makeBox("moov", mvhd + placeholderTrak)
        val originalMdatPayloadOffset = ftyp.size + placeholderMoov.size + 8

        val stco = makeStco(listOf(originalMdatPayloadOffset))
        val trak = makeBox("trak", tkhd + edts + makeBox("mdia", makeBox("minf", makeBox("stbl", stco))))
        val moov = makeBox("moov", mvhd + trak)
        val mdat = makeBox("mdat", ByteArray(16))

        val mp4 = ftyp + moov + mdat
        assertTrue(Mp4EditListStripper.hasEditList(mp4))

        val stripped = Mp4EditListStripper.stripEditLists(mp4)
        assertFalse(Mp4EditListStripper.hasEditList(stripped))
        assertEquals(mp4.size - edts.size, stripped.size)
        assertEquals(originalMdatPayloadOffset - edts.size, readStcoOffset(stripped))
    }

    @Test
    fun readDurationMs_readsMvhdAndMdhdDurationAccurately() {
        val ftyp = makeBox("ftyp", "M4A ".toByteArray(Charsets.US_ASCII))
        // mvhd version 0: 12 bytes + timescale (10000) + duration (100310) -> 10031 ms
        val mvhdPayload = ByteArray(24).apply {
            // timescale = 10000
            this[14] = 0x27
            this[15] = 0x10
            // duration = 100310 (0x000187D6)
            this[17] = 0x01
            this[18] = 0x87.toByte()
            this[19] = 0xD6.toByte()
        }
        val moov = makeBox("moov", makeBox("mvhd", mvhdPayload))
        val mp4 = ftyp + moov
        assertEquals(10_031L, Mp4EditListStripper.readDurationMs(mp4))
    }

    private fun makeCo64(offsets: List<Long>): ByteArray {
        val out = ByteArray(8 + offsets.size * 8)
        val count = offsets.size
        out[4] = ((count ushr 24) and 0xFF).toByte()
        out[5] = ((count ushr 16) and 0xFF).toByte()
        out[6] = ((count ushr 8) and 0xFF).toByte()
        out[7] = (count and 0xFF).toByte()
        offsets.forEachIndexed { idx, value ->
            val pos = 8 + idx * 8
            for (b in 0 until 8) {
                out[pos + b] = ((value ushr ((7 - b) * 8)) and 0xFF).toByte()
            }
        }
        return makeBox("co64", out)
    }

    private fun makeWideMdat(payload: ByteArray): ByteArray {
        val totalSize = 16L + payload.size
        val out = ByteArray(16 + payload.size)
        out[3] = 1 // largesize marker
        "mdat".toByteArray(Charsets.US_ASCII).copyInto(out, 4)
        for (b in 0 until 8) {
            out[8 + b] = ((totalSize ushr ((7 - b) * 8)) and 0xFF).toByte()
        }
        payload.copyInto(out, 16)
        return out
    }

    @Test
    fun normalizeForWhatsAppM4a_rewritesAndroidMediaMuxerLayoutToCanonicalM4a() {
        val ftyp = makeBox("ftyp", "mp42\u0000\u0000\u0000\u0000isommp42".toByteArray(Charsets.ISO_8859_1))
        val meta = makeBox("meta", ByteArray(24))
        val edts = makeBox("edts", ByteArray(16))
        val tkhd = makeBox("tkhd", ByteArray(12))
        val mvhd = makeBox("mvhd", ByteArray(16))
        val free = makeBox("free", ByteArray(32))
        val audioPayload = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x06)

        val draftTrak = makeBox("trak", tkhd + edts + makeBox("mdia", makeBox("minf", makeBox("stbl", makeCo64(listOf(0L))))))
        val draftMoov = makeBox("moov", mvhd + meta + draftTrak)
        val originalMdatPayloadOffset = (ftyp.size + draftMoov.size + free.size + 16).toLong()

        val co64 = makeCo64(listOf(originalMdatPayloadOffset))
        val trak = makeBox("trak", tkhd + edts + makeBox("mdia", makeBox("minf", makeBox("stbl", co64))))
        val moov = makeBox("moov", mvhd + meta + trak)
        val wideMdat = makeWideMdat(audioPayload)

        val rawAndroidM4a = ftyp + moov + free + wideMdat
        assertTrue(Mp4EditListStripper.needsWhatsAppM4aNormalization(rawAndroidM4a))

        val normalized = Mp4EditListStripper.normalizeForWhatsAppM4a(rawAndroidM4a)
        assertFalse(Mp4EditListStripper.needsWhatsAppM4aNormalization(normalized))
        assertFalse(Mp4EditListStripper.hasEditList(normalized))

        // Canonical ftyp starts with "M4A " major brand
        assertEquals("M4A ", String(normalized, 8, 4, Charsets.US_ASCII))
        // moov/meta and free removed, co64 converted to stco pointing directly to mdat payload
        assertFalse(String(normalized, Charsets.ISO_8859_1).contains("co64"))
        assertFalse(String(normalized, Charsets.ISO_8859_1).contains("meta"))
        val stcoOffset = readStcoOffset(normalized)
        assertTrue(stcoOffset > 0)
        assertEquals(audioPayload.toList(), normalized.copyOfRange(stcoOffset, stcoOffset + audioPayload.size).toList())

        // Idempotent when called a second time
        val normalizedTwice = Mp4EditListStripper.normalizeForWhatsAppM4a(normalized)
        assertEquals(normalized.toList(), normalizedTwice.toList())
    }
}
