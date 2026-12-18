package com.seventv.stickers.ui.components

import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import com.seventv.stickers.R
import com.seventv.stickers.ui.theme.ElectricCyan
import com.seventv.stickers.ui.theme.ErrorNeonRed
import com.seventv.stickers.ui.theme.GlassBorder
import com.seventv.stickers.ui.theme.GlassSurfaceCard
import com.seventv.stickers.ui.theme.NeonFuchsia
import com.seventv.stickers.ui.theme.SunsetYellow
import com.seventv.stickers.ui.theme.WhatsAppGlow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.seventv.stickers.core.domain.model.PackSticker
import com.seventv.stickers.core.media.model.StickerSpecs
import com.seventv.stickers.ui.theme.WhatsAppGreen
import java.io.File
import java.util.Locale

object StickerInspectorSheetDefaults {
    const val MAX_STATIC_BYTES: Long = StickerSpecs.STATIC_MAX_BYTES     // 100 * 1024L
    const val MAX_ANIMATED_BYTES: Long = StickerSpecs.ANIMATED_MAX_BYTES // 500 * 1024L
    const val MAX_EMOJIS: Int = 3
    const val MAX_DURATION_SECONDS: Float = 3.0f
    const val MAX_FPS: Int = StickerSpecs.ANIMATED_MAX_FPS               // 30

    val quickEmojis: List<String> = listOf("💬", "😂", "🔥", "❤️", "👍", "😮", "🎉", "💀")

    fun maxFileSizeBytes(isAnimated: Boolean): Long =
        if (isAnimated) MAX_ANIMATED_BYTES else MAX_STATIC_BYTES

    fun isFileSizeExceeded(bytes: Long, isAnimated: Boolean): Boolean =
        bytes > maxFileSizeBytes(isAnimated)

    fun formatFileSize(bytes: Long): String {
        val kb = bytes / 1024.0
        return String.format(Locale.US, "%.1f KB", kb)
    }

    fun canAddEmoji(currentEmojis: List<String>): Boolean =
        currentEmojis.size < MAX_EMOJIS

    fun formatDuration(durationSeconds: Float): String =
        String.format(Locale.US, "%.1fs", durationSeconds)

    fun formatDuration(durationMs: Long): String =
        String.format(Locale.US, "%.1fs", durationMs / 1000f)

    fun formatFps(fps: Int): String = "$fps FPS"
}

/**
 * M3 ModalBottomSheet for deep inspection of individual stickers in a pack.
 * Includes interactive WhatsApp chat simulator preview with background switcher,
 * WhatsApp keyboard emoji mappings (up to 3), live technical metrics (KB limit, duration, FPS),
 * and primary actions (Set as Tray Icon, Delete Sticker).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerInspectorSheet(
    sticker: PackSticker,
    onDismiss: () -> Unit,
    onUpdateEmojis: (List<String>) -> Unit = {},
    onDeleteSticker: () -> Unit = {},
    onSetAsTrayIcon: () -> Unit = {},
    isAnimated: Boolean = false,
    isTrayIcon: Boolean = false,
    onFullscreenClick: (() -> Unit)? = null,
    onShareSticker: (() -> Unit)? = null,
    onCreateWithAudio: (() -> Unit)? = null,
    onRemoveSound: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    var simMode by remember { mutableStateOf(ChatSimulatorMode.WHATSAPP_DARK) }
    var isEmojiPickerVisible by remember { mutableStateOf(false) }
    var isSoundPlaying by remember(sticker.id) { mutableStateOf(false) }
    var soundPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(sticker.id) {
        onDispose {
            soundPlayer?.let { mp ->
                runCatching { mp.stop() }
                runCatching { mp.release() }
            }
            soundPlayer = null
            isSoundPlaying = false
        }
    }

    val stickerFile = remember(sticker.filePath) {
        val f = File(sticker.filePath)
        if (f.isAbsolute && f.exists()) f else File(context.filesDir, sticker.filePath)
    }

    val isSizeExceeded = StickerInspectorSheetDefaults.isFileSizeExceeded(sticker.fileLength, isAnimated)
    val sizeColor = if (isSizeExceeded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    val canAddMore = StickerInspectorSheetDefaults.canAddEmoji(sticker.emojis)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = Color(0xF2160D2E),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            // Header: Emote Name & Close Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sticker.emoteName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(
                            if (isAnimated) R.string.inspector_animated_subtitle else R.string.inspector_static_subtitle
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onFullscreenClick != null) {
                        TextButton(onClick = onFullscreenClick) {
                            Text(
                                text = stringResource(R.string.inspector_expand_cta),
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.common_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Simulator Background Mode Selector (Segmented/Filter Chips)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.common_background_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilterChip(
                    selected = simMode == ChatSimulatorMode.WHATSAPP_DARK,
                    onClick = { simMode = ChatSimulatorMode.WHATSAPP_DARK },
                    label = { Text(stringResource(R.string.chat_mode_wa_dark), fontWeight = FontWeight.SemiBold) },
                    shape = RoundedCornerShape(12.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                        selectedLabelColor = ElectricCyan,
                        containerColor = GlassSurfaceCard,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = simMode == ChatSimulatorMode.WHATSAPP_DARK,
                        borderColor = if (simMode == ChatSimulatorMode.WHATSAPP_DARK) ElectricCyan else Color(0x30FFFFFF)
                    )
                )
                FilterChip(
                    selected = simMode == ChatSimulatorMode.WHATSAPP_LIGHT,
                    onClick = { simMode = ChatSimulatorMode.WHATSAPP_LIGHT },
                    label = { Text(stringResource(R.string.chat_mode_wa_light), fontWeight = FontWeight.SemiBold) },
                    shape = RoundedCornerShape(12.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                        selectedLabelColor = ElectricCyan,
                        containerColor = GlassSurfaceCard,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = simMode == ChatSimulatorMode.WHATSAPP_LIGHT,
                        borderColor = if (simMode == ChatSimulatorMode.WHATSAPP_LIGHT) ElectricCyan else Color(0x30FFFFFF)
                    )
                )
                FilterChip(
                    selected = simMode == ChatSimulatorMode.CHECKERBOARD,
                    onClick = { simMode = ChatSimulatorMode.CHECKERBOARD },
                    label = { Text(stringResource(R.string.chat_mode_checkerboard), fontWeight = FontWeight.SemiBold) },
                    shape = RoundedCornerShape(12.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                        selectedLabelColor = ElectricCyan,
                        containerColor = GlassSurfaceCard,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = simMode == ChatSimulatorMode.CHECKERBOARD,
                        borderColor = if (simMode == ChatSimulatorMode.CHECKERBOARD) ElectricCyan else Color(0x30FFFFFF)
                    )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Large Preview inside ChatSimulatorBackground with glass border
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(
                        width = 1.dp,
                        brush = Brush.horizontalGradient(
                            listOf(
                                ElectricCyan.copy(alpha = 0.35f),
                                NeonFuchsia.copy(alpha = 0.35f)
                            )
                        ),
                        shape = RoundedCornerShape(20.dp)
                    )
            ) {
                ChatSimulatorBackground(
                    mode = simMode,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(enabled = onFullscreenClick != null) { onFullscreenClick?.invoke() }
                ) {
                val bubbleColor = ChatSimulatorDefaults.bubbleColor(simMode)
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    if (bubbleColor != Color.Transparent) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = bubbleColor,
                            modifier = Modifier.size(176.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(if (stickerFile.exists()) stickerFile else sticker.filePath)
                                        .size(512, 512)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = sticker.emoteName,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(160.dp)
                                        .padding(8.dp)
                                )
                            }
                        }
                    } else {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(if (stickerFile.exists()) stickerFile else sticker.filePath)
                                .size(512, 512)
                                .crossfade(true)
                                .build(),
                            contentDescription = sticker.emoteName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(160.dp)
                        )
                    }
                }
            }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Emoji Assignment Section
            Text(
                text = stringResource(
                    R.string.inspector_emojis_title,
                    sticker.emojis.size,
                    StickerInspectorSheetDefaults.MAX_EMOJIS
                ),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                sticker.emojis.forEach { emoji ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GlassSurfaceCard,
                        border = BorderStroke(1.dp, Color(0x35FFFFFF))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                        ) {
                            Text(
                                text = emoji,
                                fontSize = 18.sp
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = {
                                    val updated = sticker.emojis.toMutableList().also { it.remove(emoji) }
                                    onUpdateEmojis(updated)
                                },
                                modifier = Modifier.size(20.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.inspector_remove_emoji_cd, emoji),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                if (canAddMore) {
                    OutlinedButton(
                        onClick = { isEmojiPickerVisible = !isEmojiPickerVisible },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.inspector_add_emoji_cd),
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Quick emoji picker drawer
            AnimatedVisibility(
                visible = isEmojiPickerVisible && canAddMore,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Text(
                        text = stringResource(R.string.inspector_quick_suggestions),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(StickerInspectorSheetDefaults.quickEmojis) { candidate ->
                            Surface(
                                shape = CircleShape,
                                color = GlassSurfaceCard,
                                border = BorderStroke(1.dp, Color(0x25FFFFFF)),
                                modifier = Modifier
                                    .size(36.dp)
                                    .clickable {
                                        if (canAddMore && candidate !in sticker.emojis) {
                                            val updated = sticker.emojis + candidate
                                            onUpdateEmojis(updated)
                                            if (updated.size >= StickerInspectorSheetDefaults.MAX_EMOJIS) {
                                                isEmojiPickerVisible = false
                                            }
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(text = candidate, fontSize = 18.sp)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Technical Metrics Row
            Text(
                text = stringResource(R.string.inspector_specs_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Metric 1: File Size
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GlassSurfaceCard,
                    border = BorderStroke(1.dp, if (isSizeExceeded) ErrorNeonRed else Color(0x25FFFFFF)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.inspector_metric_size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = StickerInspectorSheetDefaults.formatFileSize(sticker.fileLength),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isSizeExceeded) ErrorNeonRed else ElectricCyan,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (isAnimated) "≤ 500 KB" else "≤ 100 KB",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Metric 2: Duration
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GlassSurfaceCard,
                    border = BorderStroke(1.dp, Color(0x25FFFFFF)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.inspector_metric_duration),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isAnimated) {
                                StickerInspectorSheetDefaults.formatDuration(3.0f)
                            } else {
                                stringResource(R.string.inspector_metric_duration_static)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SunsetYellow,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (isAnimated) {
                                "≤ 3.0s"
                            } else {
                                stringResource(R.string.inspector_metric_duration_frame)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Metric 3: Framerate
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GlassSurfaceCard,
                    border = BorderStroke(1.dp, Color(0x25FFFFFF)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "FPS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isAnimated) {
                                StickerInspectorSheetDefaults.formatFps(30)
                            } else {
                                stringResource(R.string.inspector_metric_fps_na)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = WhatsAppGlow,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (isAnimated) {
                                "≤ 30 FPS"
                            } else {
                                stringResource(R.string.inspector_metric_duration_static)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Sound Sticker Controls (Play / Remove sound)
            val soundFile = remember(sticker.soundFilePath) {
                sticker.soundFilePath?.takeIf { it.isNotBlank() }?.let { path ->
                    val f = File(path)
                    if (f.isAbsolute && f.exists()) f else File(context.filesDir, path)
                }
            }
            if (sticker.hasSound && soundFile != null && soundFile.exists()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ElectricCyan.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.inspector_sound_badge),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = ElectricCyan
                                )
                            }
                            Text(
                                text = StickerInspectorSheetDefaults.formatFileSize(soundFile.length()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (isSoundPlaying) {
                                        soundPlayer?.let { mp ->
                                            runCatching { mp.stop() }
                                            runCatching { mp.release() }
                                        }
                                        soundPlayer = null
                                        isSoundPlaying = false
                                    } else {
                                        soundPlayer?.let { mp ->
                                            runCatching { mp.stop() }
                                            runCatching { mp.release() }
                                        }
                                        val mp = MediaPlayer()
                                        try {
                                            mp.setDataSource(context, Uri.fromFile(soundFile))
                                            mp.setOnCompletionListener {
                                                runCatching { it.release() }
                                                soundPlayer = null
                                                isSoundPlaying = false
                                            }
                                            mp.prepare()
                                            mp.start()
                                            soundPlayer = mp
                                            isSoundPlaying = true
                                        } catch (_: Exception) {
                                            runCatching { mp.release() }
                                            soundPlayer = null
                                            isSoundPlaying = false
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = Color(0xFF0F081D)
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (isSoundPlaying) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        if (isSoundPlaying) R.string.inspector_sound_stop else R.string.inspector_sound_play
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (onRemoveSound != null) {
                                OutlinedButton(
                                    onClick = {
                                        soundPlayer?.let { mp ->
                                            runCatching { mp.stop() }
                                            runCatching { mp.release() }
                                        }
                                        soundPlayer = null
                                        isSoundPlaying = false
                                        onRemoveSound()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, ErrorNeonRed.copy(alpha = 0.7f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = stringResource(R.string.inspector_sound_remove),
                                        color = ErrorNeonRed,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Action: Share WebP Image
            if (onShareSticker != null) {
                OutlinedButton(
                    onClick = {
                        onShareSticker()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.2.dp, ElectricCyan.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (isAnimated) R.string.fullscreen_share_gif else R.string.fullscreen_share_webp
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Action: Send to Sound Studio
            if (onCreateWithAudio != null) {
                OutlinedButton(
                    onClick = {
                        onCreateWithAudio()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.2.dp, SunsetYellow.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = SunsetYellow,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.inspector_add_audio_cta),
                        style = MaterialTheme.typography.labelLarge,
                        color = SunsetYellow,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Actions: Tray Icon & Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onSetAsTrayIcon()
                        onDismiss()
                    },
                    enabled = !isTrayIcon,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.2.dp,
                        if (isTrayIcon) SunsetYellow else SunsetYellow.copy(alpha = 0.8f)
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = SunsetYellow,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(
                            if (isTrayIcon) R.string.inspector_tray_current else R.string.inspector_tray_set
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = SunsetYellow,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = {
                        onDeleteSticker()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ErrorNeonRed.copy(alpha = 0.85f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.common_delete),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
