package com.seventv.stickers.core.domain.validator

import com.seventv.stickers.R
import com.seventv.stickers.core.common.text.UiText
import com.seventv.stickers.core.domain.model.PackSticker
import com.seventv.stickers.core.domain.model.StickerPack
import com.seventv.stickers.core.media.sound.Mp4EditListStripper
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

data class StickerIssue(
    val stickerId: String,
    val emoteName: String,
    val reason: String,
    val technicalDetails: String? = null,
    val reasonUiText: UiText = UiText.DynamicString(reason),
    val technicalDetailsUiText: UiText? = technicalDetails?.let { UiText.DynamicString(it) }
)

data class StickerPackInspectionReport(
    val packIdentifier: String,
    val issues: List<StickerIssue> = emptyList(),
    val packIssues: List<String> = emptyList(),
    val packIssueTexts: List<UiText> = packIssues.map { UiText.DynamicString(it) }
) {
    val isValid: Boolean get() = issues.isEmpty() && packIssues.isEmpty()
}

object StickerPackInspector {
    const val MAX_STATIC_BYTES = 100 * 1024L
    const val MAX_ANIMATED_BYTES = 500 * 1024L
    const val MAX_SOUND_BYTES = 256 * 1024L
    const val MAX_SOUND_DURATION_MS = 10_000L
    const val MIN_FRAME_DURATION_MS = 8
    const val MAX_TOTAL_DURATION_MS = 3000
    const val MAX_TRAY_BYTES = 50 * 1024L
    const val REQUIRED_DIMENSION = 512
    const val MIN_STICKERS = 3
    const val MAX_STICKERS = 30
    const val MIN_EMOJIS = 1
    const val MAX_EMOJIS = 3

    data class WebpMetadata(
        val isAnimated: Boolean,
        val frameCount: Int,
        val minFrameDurationMs: Int,
        val totalDurationMs: Int,
        val width: Int?,
        val height: Int?
    )

    fun inspect(pack: StickerPack, baseDir: File? = null): StickerPackInspectionReport {
        val issues = mutableListOf<StickerIssue>()
        val packIssues = mutableListOf<String>()
        val packIssueTexts = mutableListOf<UiText>()

        // Pack-level checks
        if (pack.stickers.size < MIN_STICKERS) {
            packIssues.add("Pack has ${pack.stickers.size} stickers. WhatsApp requires at least 3 stickers per pack.")
            packIssueTexts.add(UiText.StringResource(R.string.inspector_pack_min_stickers, pack.stickers.size))
        } else if (pack.stickers.size > MAX_STICKERS) {
            packIssues.add("Pack has ${pack.stickers.size} stickers. WhatsApp allows up to 30 stickers per pack.")
            packIssueTexts.add(UiText.StringResource(R.string.inspector_pack_max_stickers, pack.stickers.size))
        }

        // Tray icon checks
        if (pack.trayImagePath.isBlank()) {
            packIssues.add("Pack has no assigned tray icon.")
            packIssueTexts.add(UiText.StringResource(R.string.inspector_pack_missing_tray))
        } else {
            val trayFile = resolveFile(pack.trayImagePath, baseDir)
            if (trayFile.exists()) {
                if (trayFile.length() == 0L) {
                    packIssues.add("Tray icon file is empty (0 bytes).")
                    packIssueTexts.add(UiText.StringResource(R.string.inspector_pack_empty_tray))
                } else if (trayFile.length() > MAX_TRAY_BYTES) {
                    val trayKb = trayFile.length() / 1024
                    packIssues.add("Tray icon exceeds WhatsApp's 50 KB limit (${trayKb} KB > 50 KB).")
                    packIssueTexts.add(UiText.StringResource(R.string.inspector_pack_tray_too_large, trayKb))
                }
            } else if (baseDir != null || File(pack.trayImagePath).isAbsolute) {
                packIssues.add("Tray icon file does not exist: ${trayFile.name}")
                packIssueTexts.add(UiText.StringResource(R.string.inspector_pack_tray_missing_file, trayFile.name))
            }
        }

        // Check each sticker
        for (sticker in pack.stickers) {
            val file = resolveFile(sticker.filePath, baseDir)
            if (!file.exists()) {
                issues.add(
                    StickerIssue(
                        stickerId = sticker.id,
                        emoteName = sticker.emoteName,
                        reason = "Sticker file does not exist in local storage.",
                        technicalDetails = "Path: ${file.absolutePath}",
                        reasonUiText = UiText.StringResource(R.string.inspector_sticker_missing),
                        technicalDetailsUiText = UiText.StringResource(
                            R.string.inspector_sticker_missing_path,
                            file.absolutePath
                        )
                    )
                )
                continue
            }

            val length = file.length()
            if (length == 0L) {
                issues.add(
                    StickerIssue(
                        stickerId = sticker.id,
                        emoteName = sticker.emoteName,
                        reason = "Sticker file is empty (0 bytes).",
                        technicalDetails = "0 bytes",
                        reasonUiText = UiText.StringResource(R.string.inspector_sticker_empty),
                        technicalDetailsUiText = UiText.DynamicString("0 bytes")
                    )
                )
                continue
            }

            // Size checks
            if (pack.isAnimated && length > MAX_ANIMATED_BYTES) {
                val sizeKb = length / 1024
                issues.add(
                    StickerIssue(
                        stickerId = sticker.id,
                        emoteName = sticker.emoteName,
                        reason = "File exceeds WhatsApp's limit for animated stickers (${sizeKb} KB > 500 KB).",
                        technicalDetails = "$length bytes",
                        reasonUiText = UiText.StringResource(R.string.inspector_sticker_too_large_anim, sizeKb)
                    )
                )
                continue
            } else if (!pack.isAnimated && length > MAX_STATIC_BYTES) {
                val sizeKb = length / 1024
                issues.add(
                    StickerIssue(
                        stickerId = sticker.id,
                        emoteName = sticker.emoteName,
                        reason = "File exceeds WhatsApp's limit for static stickers (${sizeKb} KB > 100 KB).",
                        technicalDetails = "$length bytes",
                        reasonUiText = UiText.StringResource(R.string.inspector_sticker_too_large_static, sizeKb)
                    )
                )
                continue
            }

            // Emoji count checks (excluding blanks)
            val validEmojis = sticker.emojis.filter { it.isNotBlank() }
            if (validEmojis.size < MIN_EMOJIS) {
                issues.add(
                    StickerIssue(
                        stickerId = sticker.id,
                        emoteName = sticker.emoteName,
                        reason = "No associated emoji (WhatsApp requires 1 to 3 emojis).",
                        reasonUiText = UiText.StringResource(R.string.inspector_sticker_no_emoji)
                    )
                )
                continue
            } else if (validEmojis.size > MAX_EMOJIS) {
                issues.add(
                    StickerIssue(
                        stickerId = sticker.id,
                        emoteName = sticker.emoteName,
                        reason = "Too many associated emojis (${validEmojis.size} > max 3).",
                        reasonUiText = UiText.StringResource(R.string.inspector_sticker_too_many_emojis, validEmojis.size)
                    )
                )
                continue
            }

            // WebP structure checks
            val metadata = parseWebp(file)
            if (metadata == null) {
                issues.add(
                    StickerIssue(
                        stickerId = sticker.id,
                        emoteName = sticker.emoteName,
                        reason = "Corrupted or unsupported WebP image format.",
                        reasonUiText = UiText.StringResource(R.string.inspector_sticker_corrupt_webp)
                    )
                )
                continue
            }

            if (metadata.width != null && metadata.height != null) {
                if (metadata.width != REQUIRED_DIMENSION || metadata.height != REQUIRED_DIMENSION) {
                    issues.add(
                        StickerIssue(
                            stickerId = sticker.id,
                            emoteName = sticker.emoteName,
                            reason = "Invalid dimensions: ${metadata.width}x${metadata.height} px (WhatsApp requires 512x512 px).",
                            reasonUiText = UiText.StringResource(
                                R.string.inspector_sticker_bad_dims,
                                metadata.width,
                                metadata.height
                            )
                        )
                    )
                    continue
                }
            }

            if (pack.isAnimated) {
                if (metadata.frameCount <= 1) {
                    issues.add(
                        StickerIssue(
                            stickerId = sticker.id,
                            emoteName = sticker.emoteName,
                            reason = "Pack is animated, but this sticker is static (1 frame). WhatsApp rejects mixed packs.",
                            reasonUiText = UiText.StringResource(R.string.inspector_sticker_static_in_anim)
                        )
                    )
                    continue
                }
                if (metadata.minFrameDurationMs < MIN_FRAME_DURATION_MS) {
                    issues.add(
                        StickerIssue(
                            stickerId = sticker.id,
                            emoteName = sticker.emoteName,
                            reason = "Has frames shorter than 8 ms (${metadata.minFrameDurationMs} ms). WhatsApp requires at least 8 ms per frame.",
                            reasonUiText = UiText.StringResource(
                                R.string.inspector_sticker_short_frame,
                                metadata.minFrameDurationMs
                            )
                        )
                    )
                    continue
                }
                if (metadata.totalDurationMs > MAX_TOTAL_DURATION_MS) {
                    issues.add(
                        StickerIssue(
                            stickerId = sticker.id,
                            emoteName = sticker.emoteName,
                            reason = "Total duration exceeds WhatsApp's maximum (${metadata.totalDurationMs} ms > 3,000 ms).",
                            reasonUiText = UiText.StringResource(
                                R.string.inspector_sticker_too_long,
                                metadata.totalDurationMs
                            )
                        )
                    )
                    continue
                }
            } else {
                if (metadata.frameCount > 1) {
                    issues.add(
                        StickerIssue(
                            stickerId = sticker.id,
                            emoteName = sticker.emoteName,
                            reason = "Pack is static, but this sticker is animated (${metadata.frameCount} frames). WhatsApp rejects mixed packs.",
                            reasonUiText = UiText.StringResource(
                                R.string.inspector_sticker_anim_in_static,
                                metadata.frameCount
                            )
                        )
                    )
                    continue
                }
            }

            // Optional WhatsApp sound validation (<= 256 KB, .m4a without edts or .opus)
            val soundIssue = validateStickerSound(sticker, baseDir)
            if (soundIssue != null) {
                issues.add(soundIssue)
                continue
            }
        }

        return StickerPackInspectionReport(
            packIdentifier = pack.identifier,
            issues = issues,
            packIssues = packIssues,
            packIssueTexts = packIssueTexts
        )
    }

    private fun validateStickerSound(sticker: PackSticker, baseDir: File?): StickerIssue? {
        val rawSoundPath = sticker.soundFilePath ?: return null
        if (rawSoundPath.isBlank()) return null

        val soundFile = resolveFile(rawSoundPath, baseDir)
        if (!soundFile.exists()) {
            return StickerIssue(
                stickerId = sticker.id,
                emoteName = sticker.emoteName,
                reason = "Sound file does not exist in local storage.",
                technicalDetails = "Path: ${soundFile.absolutePath}",
                reasonUiText = UiText.StringResource(R.string.inspector_sticker_sound_missing)
            )
        }
        val length = soundFile.length()
        if (length == 0L) {
            return StickerIssue(
                stickerId = sticker.id,
                emoteName = sticker.emoteName,
                reason = "Sound file is empty (0 bytes).",
                reasonUiText = UiText.StringResource(R.string.inspector_sticker_sound_empty)
            )
        }
        val lowerName = soundFile.name.lowercase()
        if (!lowerName.endsWith(".m4a") && !lowerName.endsWith(".opus")) {
            return StickerIssue(
                stickerId = sticker.id,
                emoteName = sticker.emoteName,
                reason = "Sound file must be .opus or .m4a.",
                reasonUiText = UiText.StringResource(R.string.inspector_sticker_sound_bad_ext)
            )
        }
        if (length > MAX_SOUND_BYTES) {
            val sizeKb = length / 1024
            return StickerIssue(
                stickerId = sticker.id,
                emoteName = sticker.emoteName,
                reason = "Sound exceeds WhatsApp's 256 KB limit (${sizeKb} KB > 256 KB).",
                reasonUiText = UiText.StringResource(R.string.inspector_sticker_sound_too_large, sizeKb)
            )
        }
        if (lowerName.endsWith(".m4a")) {
            val bytes = runCatching { soundFile.readBytes() }.getOrNull()
            if (bytes != null) {
                if (Mp4EditListStripper.hasEditList(bytes)) {
                    return StickerIssue(
                        stickerId = sticker.id,
                        emoteName = sticker.emoteName,
                        reason = "M4A sound contains an edit list (edts) unsupported by WhatsApp.",
                        reasonUiText = UiText.StringResource(R.string.inspector_sticker_sound_has_edit_list)
                    )
                }
                val durationMs = Mp4EditListStripper.readDurationMs(bytes)
                if (durationMs > MAX_SOUND_DURATION_MS) {
                    return StickerIssue(
                        stickerId = sticker.id,
                        emoteName = sticker.emoteName,
                        reason = "Sound exceeds WhatsApp's 10s limit ($durationMs ms > 10,000 ms).",
                        reasonUiText = UiText.StringResource(R.string.inspector_sticker_sound_too_long, durationMs)
                    )
                }
            }
        }
        return null
    }

    private fun resolveFile(filePath: String, baseDir: File?): File {
        val f = File(filePath)
        return if (f.isAbsolute && f.exists()) {
            f
        } else if (baseDir != null) {
            val relative = File(baseDir, filePath)
            if (relative.exists()) relative else f
        } else {
            f
        }
    }

    fun parseWebp(file: File): WebpMetadata? {
        return try {
            val bytes = file.readBytes()
            if (bytes.size < 12) return null
            val riff = String(bytes, 0, 4, Charsets.US_ASCII)
            val webp = String(bytes, 8, 4, Charsets.US_ASCII)
            if (riff != "RIFF" || webp != "WEBP") return null

            var offset = 12
            var isAnimated = false
            var frameCount = 0
            var minFrameDuration = Int.MAX_VALUE
            var totalDuration = 0
            var width: Int? = null
            var height: Int? = null

            while (offset + 8 <= bytes.size) {
                val chunkHeader = String(bytes, offset, 4, Charsets.US_ASCII)
                val chunkSize = ByteBuffer.wrap(bytes, offset + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                val payloadOffset = offset + 8

                if (payloadOffset + chunkSize > bytes.size) {
                    // Chunk goes beyond file bounds; truncated
                    break
                }

                when (chunkHeader) {
                    "VP8X" -> {
                        if (chunkSize >= 10) {
                            val flags = bytes[payloadOffset].toInt()
                            isAnimated = (flags and 0x02) != 0
                            val wMinus1 = (bytes[payloadOffset + 4].toInt() and 0xFF) or
                                ((bytes[payloadOffset + 5].toInt() and 0xFF) shl 8) or
                                ((bytes[payloadOffset + 6].toInt() and 0xFF) shl 16)
                            val hMinus1 = (bytes[payloadOffset + 7].toInt() and 0xFF) or
                                ((bytes[payloadOffset + 8].toInt() and 0xFF) shl 8) or
                                ((bytes[payloadOffset + 9].toInt() and 0xFF) shl 16)
                            width = wMinus1 + 1
                            height = hMinus1 + 1
                        }
                    }
                    "ANMF" -> {
                        frameCount++
                        if (chunkSize >= 16) {
                            val duration = (bytes[payloadOffset + 12].toInt() and 0xFF) or
                                ((bytes[payloadOffset + 13].toInt() and 0xFF) shl 8) or
                                ((bytes[payloadOffset + 14].toInt() and 0xFF) shl 16)
                            totalDuration += duration
                            minFrameDuration = min(minFrameDuration, duration)
                        }
                    }
                    "VP8 " -> {
                        if (width == null && chunkSize >= 10) {
                            // VP8 lossy bitstream starts with 3-byte frame tag, then 3 bytes start code 0x9d 0x01 0x2a
                            if (bytes[payloadOffset + 3] == 0x9D.toByte() &&
                                bytes[payloadOffset + 4] == 0x01.toByte() &&
                                bytes[payloadOffset + 5] == 0x2A.toByte()
                            ) {
                                val wRaw = (bytes[payloadOffset + 6].toInt() and 0xFF) or
                                    ((bytes[payloadOffset + 7].toInt() and 0xFF) shl 8)
                                val hRaw = (bytes[payloadOffset + 8].toInt() and 0xFF) or
                                    ((bytes[payloadOffset + 9].toInt() and 0xFF) shl 8)
                                width = wRaw and 0x3FFF
                                height = hRaw and 0x3FFF
                            }
                        }
                    }
                    "VP8L" -> {
                        if (width == null && chunkSize >= 5) {
                            // 1 byte signature 0x2f, then 14 bits width-1, 14 bits height-1
                            if (bytes[payloadOffset] == 0x2F.toByte()) {
                                val b1 = bytes[payloadOffset + 1].toInt() and 0xFF
                                val b2 = bytes[payloadOffset + 2].toInt() and 0xFF
                                val b3 = bytes[payloadOffset + 3].toInt() and 0xFF
                                val b4 = bytes[payloadOffset + 4].toInt() and 0xFF
                                val w14 = (b1 or (b2 shl 8)) and 0x3FFF
                                val h14 = ((b2 shr 6) or (b3 shl 2) or ((b4 and 0x0F) shl 10)) and 0x3FFF
                                width = w14 + 1
                                height = h14 + 1
                            }
                        }
                    }
                }

                // RIFF chunks are padded to even 2-byte boundaries
                val paddedSize = if (chunkSize % 2L != 0L) chunkSize + 1L else chunkSize
                offset = (payloadOffset + paddedSize).toInt()
            }

            val finalFrameCount = if (frameCount > 0) frameCount else 1
            WebpMetadata(
                isAnimated = isAnimated,
                frameCount = finalFrameCount,
                minFrameDurationMs = if (frameCount > 0 && minFrameDuration != Int.MAX_VALUE) minFrameDuration else 0,
                totalDurationMs = totalDuration,
                width = width,
                height = height
            )
        } catch (_: Exception) {
            null
        }
    }
}
