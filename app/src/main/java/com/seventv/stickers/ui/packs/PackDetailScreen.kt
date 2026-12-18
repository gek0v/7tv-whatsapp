package com.seventv.stickers.ui.packs

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.seventv.stickers.ui.theme.ElectricCyan
import com.seventv.stickers.ui.theme.NeonFuchsia
import com.seventv.stickers.ui.theme.SunsetYellow
import com.seventv.stickers.ui.theme.ErrorNeonRed
import com.seventv.stickers.ui.theme.GlassSurfaceCard
import com.seventv.stickers.ui.theme.GlassBorder
import com.seventv.stickers.ui.theme.GlassGlowFuchsia
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import com.seventv.stickers.core.domain.validator.StickerIssue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.seventv.stickers.R
import com.seventv.stickers.SevenTvApplication
import com.seventv.stickers.core.common.result.StickerResult
import com.seventv.stickers.core.domain.model.PackSticker
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalHapticFeedback
import com.seventv.stickers.ui.components.CoilSetup
import com.seventv.stickers.ui.components.EmotePeekAction
import com.seventv.stickers.ui.components.EmotePeekHost
import com.seventv.stickers.ui.components.EmotePeekPayload
import com.seventv.stickers.ui.components.LocalEmotePeekController
import com.seventv.stickers.ui.components.emotePeekGesture
import com.seventv.stickers.ui.components.rememberEmotePeekState
import com.seventv.stickers.ui.components.EmoteCardDefaults
import com.seventv.stickers.ui.components.ChatSimulatorBackground
import com.seventv.stickers.ui.components.ChatSimulatorMode
import com.seventv.stickers.ui.components.DraftBottomSheetDefaults
import com.seventv.stickers.ui.components.EmoteFullscreenViewer
import com.seventv.stickers.ui.components.EmoteFullscreenViewerDefaults
import com.seventv.stickers.ui.components.StickerInspectorSheet
import com.seventv.stickers.ui.components.WhatsAppAddButton
import com.seventv.stickers.whatsapp.StickerContentProvider
import com.seventv.stickers.whatsapp.WhatsAppIntentHelper
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PackDetailScreen(
    packId: String,
    viewModel: PacksViewModel,
    onNavigateBack: () -> Unit,
    onCreateWithAudio: ((PackSticker, Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var inspectedSticker by remember { mutableStateOf<PackSticker?>(null) }
    var fullscreenSticker by remember { mutableStateOf<PackSticker?>(null) }
    val gridState = rememberLazyGridState()
    val slotZeroFlashAnim = remember { Animatable(0f) }
    var dragStartFirstStickerId by remember { mutableStateOf<String?>(null) }
    val externalPeekController = LocalEmotePeekController.current
    val localPeekState = rememberEmotePeekState()
    val peekState = externalPeekController ?: localPeekState
    val haptic = LocalHapticFeedback.current

    val shareSticker: (PackSticker, Boolean) -> Unit = { targetSticker, isAnimated ->
        val shareManager = (context.applicationContext as SevenTvApplication).container.stickerShareManager
        coroutineScope.launch {
            val preparingJob = coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    message = context.getString(R.string.share_preparing),
                    duration = SnackbarDuration.Short
                )
            }
            try {
                when (val result = shareManager.prepareStickerForShare(targetSticker, isAnimated = isAnimated)) {
                    is StickerResult.Success -> {
                        preparingJob.cancel()
                        snackbarHostState.currentSnackbarData?.dismiss()
                        if (!shareManager.launchShare(context, result.data)) {
                            snackbarHostState.showSnackbar(context.getString(R.string.share_no_app))
                        }
                    }
                    is StickerResult.Failure -> {
                        preparingJob.cancel()
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.share_prepare_error_detail, result.error.toString())
                        )
                    }
                }
            } catch (e: Exception) {
                preparingJob.cancel()
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(context.getString(R.string.share_failed, e.message ?: ""))
            }
        }
    }

    val addPackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val validationError = result.data?.getStringExtra("validation_error")
        if (!validationError.isNullOrBlank()) {
            if (validationError.contains("handleStickerPackPreviewResult", ignoreCase = true)) {
                viewModel.onWhatsAppPreviewValidationFailed(packId)
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.pack_detail_preview_rejected)
                    )
                }
            } else {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.packs_wa_preview_error, validationError)
                    )
                }
            }
            viewModel.syncWhitelist(context, packId)
        } else if (result.resultCode == android.app.Activity.RESULT_OK) {
            viewModel.markPackSynced(packId)
        } else {
            viewModel.syncWhitelist(context, packId)
        }
    }

    LaunchedEffect(packId) {
        viewModel.onSelectPackDetail(packId)
        viewModel.syncWhitelist(context, packId)
    }

    // Handle user feedback message
    LaunchedEffect(state.userFeedbackMessage) {
        val msg = state.userFeedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg.asString(context))
        viewModel.onClearFeedbackMessage()
    }

    // Handle WhatsApp Export Events
    LaunchedEffect(state.exportEvent) {
        val event = state.exportEvent ?: return@LaunchedEffect
        when (event) {
            is WhatsAppExportEvent.LaunchIntent -> {
                val intent = WhatsAppIntentHelper.createAddPackIntent(
                    authority = StickerContentProvider.AUTHORITY,
                    packIdentifier = event.pack.identifier,
                    packName = event.pack.name,
                    context = context
                )
                try {
                    addPackLauncher.launch(intent)
                } catch (e: Exception) {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.packs_open_wa_error, e.message ?: "")
                    )
                }
                viewModel.onClearExportEvent()
            }
            is WhatsAppExportEvent.Error -> {
                snackbarHostState.showSnackbar(event.message.asString(context))
                viewModel.onClearExportEvent()
            }
            WhatsAppExportEvent.WhatsAppNotInstalled -> {
                // Handled via Dialog below
            }
        }
    }

    LaunchedEffect(state.syncState) {
        when (val sync = state.syncState) {
            is PackSyncState.UpToDate -> {
                snackbarHostState.showSnackbar(context.getString(R.string.pack_detail_up_to_date))
                viewModel.onDismissSyncDialog()
            }
            is PackSyncState.Error -> {
                snackbarHostState.showSnackbar(sync.message.asString(context))
                viewModel.onDismissSyncDialog()
            }
            else -> Unit
        }
    }

    val pack = state.selectedPackDetail

    val screenBody: @Composable () -> Unit = {
    BackHandler(enabled = state.isReorderMode) {
        viewModel.onSetReorderMode(false)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                title = {
                    if (pack != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = pack.name,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            IconButton(
                                onClick = { viewModel.onOpenRenameDialog(pack) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = stringResource(R.string.pack_detail_rename_cd),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.nav_pack_detail),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    if (pack != null) {
                        if (pack.stickers.size > 1) {
                            FilledTonalButton(
                                onClick = { viewModel.onToggleReorderMode() },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (state.isReorderMode) SunsetYellow else ElectricCyan.copy(alpha = 0.2f),
                                    contentColor = if (state.isReorderMode) Color(0xFF160D2E) else ElectricCyan
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.padding(end = 4.dp)
                            ) {
                                Icon(
                                    imageVector = if (state.isReorderMode) Icons.Default.Check else Icons.Default.SwapVert,
                                    contentDescription = stringResource(
                                        if (state.isReorderMode) R.string.pack_detail_reorder_finish_cd else R.string.pack_detail_reorder_start_cd
                                    ),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(
                                        if (state.isReorderMode) R.string.pack_detail_reorder_done else R.string.pack_detail_reorder_start
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (pack.originSetId != null) {
                            IconButton(
                                onClick = { viewModel.onCheckPackUpdates(pack) },
                                enabled = state.syncState !is PackSyncState.Checking
                            ) {
                                if (state.syncState is PackSyncState.Checking) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = stringResource(R.string.pack_detail_sync_cd),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { viewModel.onOpenAddStickersDialog() }) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.pack_detail_add_stickers_cd),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        FilledTonalButton(
                            onClick = { viewModel.onAddPackToWhatsApp(context, pack) },
                            colors = if (pack.isWhitelisted && pack.hasPendingChanges) {
                                ButtonDefaults.filledTonalButtonColors(
                                    containerColor = SunsetYellow,
                                    contentColor = Color(0xFF0F081D)
                                )
                            } else {
                                ButtonDefaults.filledTonalButtonColors()
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    when {
                                        !pack.isWhitelisted -> R.string.pack_detail_wa_add_btn
                                        pack.hasPendingChanges -> R.string.pack_detail_wa_update_btn
                                        else -> R.string.pack_status_synced
                                    }
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        if (pack == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Pack Health Indicator
                val stickerCount = pack.stickers.size
                val progress = (stickerCount / DraftBottomSheetDefaults.MAX_STICKERS.toFloat()).coerceIn(0f, 1f)
                val isBelowMinimum = stickerCount < DraftBottomSheetDefaults.MIN_STICKERS

                Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                    color = com.seventv.stickers.ui.theme.GlassSurfaceCard,
                    border = BorderStroke(1.dp, com.seventv.stickers.ui.theme.GlassBorderCyan.copy(alpha = 0.4f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.pack_detail_capacity_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = com.seventv.stickers.ui.theme.DarkOnSurfaceVariant
                            )
                            Text(
                                text = "$stickerCount / ${DraftBottomSheetDefaults.MAX_STICKERS}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isBelowMinimum) MaterialTheme.colorScheme.error else com.seventv.stickers.ui.theme.ElectricCyan
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(MaterialTheme.shapes.small),
                            color = when {
                                isBelowMinimum -> MaterialTheme.colorScheme.error
                                stickerCount >= DraftBottomSheetDefaults.MAX_STICKERS -> com.seventv.stickers.ui.theme.WhatsAppGlow
                                else -> com.seventv.stickers.ui.theme.ElectricCyan
                            },
                            trackColor = Color(0x30FFFFFF)
                        )

                        if (isBelowMinimum) {
                            val missing = DraftBottomSheetDefaults.MIN_STICKERS - stickerCount
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(
                                        R.string.pack_detail_missing_min_stickers,
                                        missing,
                                        DraftBottomSheetDefaults.MIN_STICKERS
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                // Chat Simulator Mode Selector with neon glassmorphism pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.common_background_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = com.seventv.stickers.ui.theme.DarkOnSurfaceVariant
                    )
                    val isDark = state.chatSimulatorMode == ChatSimulatorMode.WHATSAPP_DARK
                    FilterChip(
                        selected = isDark,
                        onClick = { viewModel.onSetChatSimulatorMode(ChatSimulatorMode.WHATSAPP_DARK) },
                        label = { Text(stringResource(R.string.chat_mode_wa_dark)) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isDark) com.seventv.stickers.ui.theme.ElectricCyan else Color(0x35FFFFFF)
                        ),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0x3501CDFE),
                            selectedLabelColor = com.seventv.stickers.ui.theme.ElectricCyan,
                            containerColor = com.seventv.stickers.ui.theme.GlassSurfaceDark,
                            labelColor = com.seventv.stickers.ui.theme.DarkOnSurfaceVariant
                        )
                    )
                    val isLight = state.chatSimulatorMode == ChatSimulatorMode.WHATSAPP_LIGHT
                    FilterChip(
                        selected = isLight,
                        onClick = { viewModel.onSetChatSimulatorMode(ChatSimulatorMode.WHATSAPP_LIGHT) },
                        label = { Text(stringResource(R.string.chat_mode_wa_light)) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isLight) com.seventv.stickers.ui.theme.NeonFuchsia else Color(0x35FFFFFF)
                        ),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0x35FF71CE),
                            selectedLabelColor = com.seventv.stickers.ui.theme.NeonFuchsia,
                            containerColor = com.seventv.stickers.ui.theme.GlassSurfaceDark,
                            labelColor = com.seventv.stickers.ui.theme.DarkOnSurfaceVariant
                        )
                    )
                    val isChecker = state.chatSimulatorMode == ChatSimulatorMode.CHECKERBOARD
                    FilterChip(
                        selected = isChecker,
                        onClick = { viewModel.onSetChatSimulatorMode(ChatSimulatorMode.CHECKERBOARD) },
                        label = { Text(stringResource(R.string.chat_mode_checkerboard)) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isChecker) com.seventv.stickers.ui.theme.SunsetYellow else Color(0x35FFFFFF)
                        ),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0x35FFFB96),
                            selectedLabelColor = com.seventv.stickers.ui.theme.SunsetYellow,
                            containerColor = com.seventv.stickers.ui.theme.GlassSurfaceDark,
                            labelColor = com.seventv.stickers.ui.theme.DarkOnSurfaceVariant
                        )
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Diagnostic Warning Banner
                if (state.stickerIssues.isNotEmpty() || (state.packDiagnosticReport != null && !state.packDiagnosticReport!!.isValid)) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .clickable { viewModel.onOpenDiagnosticDialog() },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (state.stickerIssues.isNotEmpty()) {
                                        stringResource(R.string.pack_detail_issues_banner, state.stickerIssues.size)
                                    } else {
                                        stringResource(R.string.pack_detail_incompatible_banner)
                                    },
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.pack_detail_issues_tap_hint),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { viewModel.onOpenDiagnosticDialog() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(stringResource(R.string.pack_detail_issues_review), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                val currentStickers by rememberUpdatedState(pack.stickers)
                val dragDropState = rememberGridDragDropState(
                    gridState = gridState,
                    onMove = { fromIndex, toIndex ->
                        viewModel.onMoveSticker(pack.identifier, fromIndex, toIndex)
                    },
                    onDragStart = {
                        viewModel.onDragStarted()
                    },
                    onDragEnd = {
                        val changedSlotZero = dragStartFirstStickerId != null &&
                            currentStickers.firstOrNull()?.id != dragStartFirstStickerId
                        viewModel.onPersistStickerOrder(
                            packIdentifier = pack.identifier,
                            orderedStickerIds = currentStickers.map { it.id }
                        )
                        if (changedSlotZero) {
                            coroutineScope.launch {
                                slotZeroFlashAnim.snapTo(1f)
                                slotZeroFlashAnim.animateTo(0f, tween(durationMillis = 700))
                            }
                        }
                    },
                    onDragCancel = {
                        viewModel.onDragCancelled(pack.identifier)
                    }
                )
                dragDropState.updateCallbacks(
                    onMove = { fromIndex, toIndex ->
                        viewModel.onMoveSticker(pack.identifier, fromIndex, toIndex)
                    },
                    onDragStart = {
                        viewModel.onDragStarted()
                    },
                    onDragEnd = {
                        val changedSlotZero = dragStartFirstStickerId != null &&
                            currentStickers.firstOrNull()?.id != dragStartFirstStickerId
                        viewModel.onPersistStickerOrder(
                            packIdentifier = pack.identifier,
                            orderedStickerIds = currentStickers.map { it.id }
                        )
                        if (changedSlotZero) {
                            coroutineScope.launch {
                                slotZeroFlashAnim.snapTo(1f)
                                slotZeroFlashAnim.animateTo(0f, tween(durationMillis = 700))
                            }
                        }
                    },
                    onDragCancel = {
                        viewModel.onDragCancelled(pack.identifier)
                    },
                    onSlotZeroChanged = {}
                )

                LaunchedEffect(dragDropState.isDragging) {
                    while (dragDropState.isDragging) {
                        dragDropState.performAutoscrollStepIfNeeded()
                        delay(16L)
                    }
                }

                val isReorderActive = state.isReorderMode || dragDropState.isDragging
                val infiniteTransition = rememberInfiniteTransition(label = "reorderWobble")
                val wobbleAngle by infiniteTransition.animateFloat(
                    initialValue = -1.1f,
                    targetValue = 1.1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 220),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "wobbleAngle"
                )

                AnimatedVisibility(visible = isReorderActive) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SunsetYellow.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, SunsetYellow.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.pack_detail_reorder_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = SunsetYellow,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }

                // Sticker Grid wrapped in Chat Simulator Background with glass frame
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .border(
                            width = 1.dp,
                            brush = Brush.horizontalGradient(
                                listOf(
                                    ElectricCyan.copy(alpha = 0.35f),
                                    NeonFuchsia.copy(alpha = 0.35f)
                                )
                            ),
                            shape = RoundedCornerShape(22.dp)
                        )
                ) {
                    ChatSimulatorBackground(
                        mode = state.chatSimulatorMode,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (pack.stickers.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.pack_detail_empty_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.pack_detail_empty_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                androidx.compose.material3.Button(
                                    onClick = { viewModel.onOpenAddStickersDialog() }
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.pack_detail_empty_cta))
                                }
                            }
                        } else {
                            LazyVerticalGrid(
                                state = gridState,
                                userScrollEnabled = !peekState.isActive && !dragDropState.isDragging,
                                columns = GridCells.Fixed(3),
                                contentPadding = PaddingValues(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(pack.identifier, state.isReorderMode) {
                                        if (state.isReorderMode) {
                                            detectDragGestures(
                                                onDragStart = { offset ->
                                                    dragStartFirstStickerId = currentStickers.firstOrNull()?.id
                                                    dragDropState.onStartDrag(offset)
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragDropState.onDragBy(dragAmount)
                                                },
                                                onDragEnd = { dragDropState.onFinishDrag() },
                                                onDragCancel = { dragDropState.onCancelDrag() }
                                            )
                                        }
                                    }
                            ) {
                                itemsIndexed(pack.stickers, key = { _, sticker -> sticker.id }) { index, sticker ->
                                    val isDragged = dragDropState.draggingItemKey == sticker.id
                                    val targetScale = if (isDragged) 1.08f else 1f
                                    val animatedScale by animateFloatAsState(
                                        targetValue = targetScale,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        ),
                                        label = "dragScale"
                                    )
                                    val itemWobble = if (isReorderActive && !isDragged) {
                                        if (index % 2 == 0) wobbleAngle else -wobbleAngle
                                    } else {
                                        0f
                                    }

                                    Box(
                                        modifier = Modifier
                                            .then(
                                                if (!isDragged) {
                                                    Modifier.animateItemPlacement(
                                                        animationSpec = spring(
                                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                                            stiffness = Spring.StiffnessMediumLow
                                                        )
                                                    )
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .zIndex(if (isDragged) 10f else 0f)
                                            .graphicsLayer {
                                                if (isDragged) {
                                                    val translation = dragDropState.currentItemTranslation(sticker.id)
                                                    translationX = translation.x
                                                    translationY = translation.y
                                                } else {
                                                    translationX = 0f
                                                    translationY = 0f
                                                }
                                                scaleX = animatedScale
                                                scaleY = animatedScale
                                                rotationZ = itemWobble
                                            }
                                    ) {
                                        PackStickerCell(
                                            sticker = sticker,
                                            isTrayIcon = index == 0,
                                            isDragged = isDragged,
                                            isReorderActive = isReorderActive,
                                            trayFlashAlpha = { if (index == 0) slotZeroFlashAnim.value else 0f },
                                        issue = state.stickerIssues[sticker.id],
                                        onClick = {
                                            if (!state.isReorderMode && !dragDropState.isDragging) {
                                                inspectedSticker = sticker
                                            }
                                        },
                                        onPreviewClick = {
                                            if (!state.isReorderMode && !dragDropState.isDragging) {
                                                fullscreenSticker = sticker
                                            }
                                        },
                                        onDeleteClick = {
                                            if (!dragDropState.isDragging) {
                                                viewModel.onOpenDeleteStickerDialog(sticker)
                                            }
                                        },
                                        onIssueClick = { viewModel.onOpenDiagnosticDialog() },
                                        onPeekStart = { bounds ->
                                            val file = File(sticker.filePath).let { f ->
                                                if (f.isAbsolute && f.exists()) f else File(context.filesDir, sticker.filePath)
                                            }
                                            peekState.show(
                                                EmotePeekPayload(
                                                    id = sticker.id,
                                                    name = sticker.emoteName,
                                                    isAnimated = pack.isAnimated,
                                                    imageModel = if (file.exists()) file else sticker.filePath,
                                                    placeholderCacheKey = CoilSetup.packStickerPreviewCacheKey(sticker.id),
                                                    sourceLabel = pack.name,
                                                    metadataText = EmoteFullscreenViewerDefaults.formatFileSize(sticker.fileLength),
                                                    sourceBoundsInRoot = bounds,
                                                    actions = listOf(
                                                        EmotePeekAction(
                                                            id = "remove",
                                                            label = context.getString(R.string.common_remove),
                                                            icon = Icons.Default.Delete,
                                                            accentColor = ErrorNeonRed,
                                                            onClick = { viewModel.onOpenDeleteStickerDialog(sticker) }
                                                        ),
                                                        EmotePeekAction(
                                                            id = "inspect",
                                                            label = context.getString(R.string.common_inspect),
                                                            icon = Icons.Default.ZoomIn,
                                                            accentColor = ElectricCyan,
                                                            onClick = { inspectedSticker = sticker }
                                                        ),
                                                        EmotePeekAction(
                                                            id = "share",
                                                            label = context.getString(R.string.common_share),
                                                            icon = Icons.Default.Share,
                                                            accentColor = NeonFuchsia,
                                                            onClick = { shareSticker(sticker, pack.isAnimated) }
                                                        ),
                                                        if (onCreateWithAudio != null) {
                                                            EmotePeekAction(
                                                                id = "audio",
                                                                label = context.getString(R.string.common_audio),
                                                                icon = Icons.Default.MusicNote,
                                                                accentColor = SunsetYellow,
                                                                onClick = { onCreateWithAudio(sticker, pack.isAnimated) }
                                                            )
                                                        } else null
                                                    ).filterNotNull()
                                                )
                                            )
                                        },
                                        onPeekMove = { pos -> peekState.updatePointer(pos) },
                                        onPeekRelease = { peekState.onRelease(haptic) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

                // Bottom Export Button
                WhatsAppAddButton(
                    isWhitelisted = pack.isWhitelisted,
                    hasPendingChanges = pack.hasPendingChanges,
                    onClick = { viewModel.onAddPackToWhatsApp(context, pack) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }
    }

    // Sticker Inspector Sheet Integration
    if (inspectedSticker != null && pack != null) {
        val currentInspectedSticker = pack.stickers.firstOrNull { it.id == inspectedSticker!!.id } ?: inspectedSticker!!
        StickerInspectorSheet(
            sticker = currentInspectedSticker,
            onDismiss = { inspectedSticker = null },
            onUpdateEmojis = { emojis ->
                viewModel.onUpdateStickerEmojis(pack.identifier, currentInspectedSticker.id, emojis)
                inspectedSticker = currentInspectedSticker.copy(emojis = emojis)
            },
            onDeleteSticker = {
                val toDelete = currentInspectedSticker
                inspectedSticker = null
                viewModel.onOpenDeleteStickerDialog(toDelete)
            },
            onSetAsTrayIcon = {
                val targetId = currentInspectedSticker.id
                inspectedSticker = null
                viewModel.onSetStickerAsTrayIcon(pack.identifier, targetId)
                coroutineScope.launch {
                    slotZeroFlashAnim.snapTo(1f)
                    slotZeroFlashAnim.animateTo(0f, tween(durationMillis = 700))
                }
            },
            isAnimated = pack.isAnimated,
            isTrayIcon = pack.stickers.firstOrNull()?.id == currentInspectedSticker.id,
            onFullscreenClick = {
                fullscreenSticker = currentInspectedSticker
            },
            onShareSticker = {
                val targetSticker = currentInspectedSticker
                val shareManager = (context.applicationContext as SevenTvApplication).container.stickerShareManager
                coroutineScope.launch {
                    when (val result = shareManager.prepareStickerForShare(targetSticker, isAnimated = pack.isAnimated)) {
                        is StickerResult.Success -> {
                            if (!shareManager.launchShare(context, result.data)) {
                                snackbarHostState.showSnackbar(context.getString(R.string.share_no_app))
                            }
                        }
                        is StickerResult.Failure -> {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.share_prepare_error_detail, result.error.toString())
                            )
                        }
                    }
                }
            },
            onCreateWithAudio = onCreateWithAudio?.let { cb ->
                { cb(currentInspectedSticker, pack.isAnimated) }
            },
            onRemoveSound = if (currentInspectedSticker.hasSound) {
                {
                    val targetId = currentInspectedSticker.id
                    inspectedSticker = currentInspectedSticker.copy(soundFilePath = null)
                    viewModel.onRemoveStickerSound(pack.identifier, targetId)
                }
            } else {
                null
            }
        )
    }

    // Delete Sticker Confirmation Dialog
    if (state.isDeleteStickerConfirmDialogOpen && state.stickerToDelete != null && pack != null) {
        val sticker = state.stickerToDelete!!
        val willBeBelowMinimum = pack.stickers.size <= DraftBottomSheetDefaults.MIN_STICKERS
        AlertDialog(
            onDismissRequest = { viewModel.onDismissDeleteStickerDialog() },
            title = {
                Text(
                    text = stringResource(
                        if (willBeBelowMinimum) R.string.pack_detail_delete_warning_title else R.string.pack_detail_delete_title
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                if (willBeBelowMinimum) {
                    Text(
                        text = stringResource(
                            R.string.pack_detail_delete_below_min,
                            sticker.emoteName,
                            pack.stickers.size - 1,
                            DraftBottomSheetDefaults.MIN_STICKERS
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = stringResource(R.string.pack_detail_delete_confirm, sticker.emoteName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.onConfirmDeleteSticker(pack.identifier) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.common_delete), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onDismissDeleteStickerDialog() }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    // Rename Pack Dialog
    if (state.isRenameDialogOpen && state.packToRename != null) {
        val p = state.packToRename!!
        var newName by remember(p.identifier) { mutableStateOf(p.name) }
        AlertDialog(
            onDismissRequest = { viewModel.onDismissRenameDialog() },
            title = {
                Text(
                    text = stringResource(R.string.packs_rename_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.packs_rename_prompt),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.isNotBlank()) {
                            viewModel.onConfirmRename(newName)
                        }
                    },
                    enabled = newName.isNotBlank()
                ) {
                    Text(stringResource(R.string.common_save), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onDismissRenameDialog() }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    // Add Stickers Modal
    if (state.isAddStickersDialogOpen && pack != null) {
        AddStickersModal(
            pack = pack,
            viewModel = viewModel,
            onDismiss = { viewModel.onDismissAddStickersDialog() }
        )
    }

    // WhatsApp Not Installed Dialog
    if (state.exportEvent is WhatsAppExportEvent.WhatsAppNotInstalled) {
        AlertDialog(
            onDismissRequest = { viewModel.onClearExportEvent() },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.packs_wa_missing_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            text = {
                Text(
                    text = stringResource(R.string.packs_wa_any_missing_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.onClearExportEvent() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(stringResource(R.string.common_got_it), fontWeight = FontWeight.Bold)
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    // Channel Pack Synchronization Dialog
    val syncState = state.syncState
    if (syncState is PackSyncState.NewEmotesAvailable && pack != null) {
        AlertDialog(
            onDismissRequest = { if (!state.isApplyingSync) viewModel.onDismissSyncDialog() },
            title = {
                Text(
                    text = stringResource(R.string.pack_detail_sync_new_title, syncState.streamerName),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(
                            R.string.pack_detail_sync_new_body,
                            syncState.newEmotes.size,
                            syncState.availableSlots
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(syncState.newEmotes) { emote ->
                            val isSelected = state.selectedSyncEmoteIds.contains(emote.id)
                            Card(
                                onClick = { viewModel.onToggleSyncEmoteSelection(emote.id, syncState.availableSlots) },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                                ),
                                border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier.size(72.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(emote.bestAssetUrl)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = emote.name,
                                        modifier = Modifier.size(48.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.onApplySyncUpdates() },
                    enabled = !state.isApplyingSync && state.selectedSyncEmoteIds.isNotEmpty()
                ) {
                    if (state.isApplyingSync) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.pack_detail_sync_adding))
                    } else {
                        Text(stringResource(R.string.pack_detail_sync_add_count, state.selectedSyncEmoteIds.size))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.onDismissSyncDialog() },
                    enabled = !state.isApplyingSync
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    // WhatsApp Diagnostic Dialog
    if (state.isDiagnosticDialogOpen && pack != null) {
        AlertDialog(
            onDismissRequest = { viewModel.onDismissDiagnosticDialog() },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.pack_detail_diagnostic_title),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (state.packDiagnosticReport?.packIssueTexts?.isNotEmpty() == true) {
                        for (packIssue in state.packDiagnosticReport!!.packIssueTexts) {
                            Text(
                                text = "• ${packIssue.asString()}",
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    if (state.stickerIssues.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.pack_detail_diagnostic_intro),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(state.stickerIssues.values.toList(), key = { it.stickerId }) { issue ->
                                val sticker = pack.stickers.find { it.id == issue.stickerId }
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                    ),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (sticker != null) {
                                            val file = remember(sticker.filePath) {
                                                val f = File(sticker.filePath)
                                                if (f.isAbsolute && f.exists()) f else File(context.filesDir, sticker.filePath)
                                            }
                                            AsyncImage(
                                                model = file,
                                                contentDescription = issue.emoteName,
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = issue.emoteName,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                text = issue.reasonUiText.asString(),
                                                color = MaterialTheme.colorScheme.error,
                                                fontSize = 11.sp,
                                                lineHeight = 14.sp
                                            )
                                        }
                                        if (sticker != null) {
                                            IconButton(
                                                onClick = {
                                                    viewModel.onOpenDeleteStickerDialog(sticker)
                                                },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = stringResource(R.string.common_delete),
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (state.packDiagnosticReport?.packIssues?.isEmpty() == true) {
                        Text(
                            text = stringResource(R.string.pack_detail_diagnostic_empty),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp
                        )
                    }
                }
            },
            confirmButton = {
                if (state.stickerIssues.isNotEmpty()) {
                    Button(
                        onClick = { viewModel.onDeleteInvalidStickers(pack.identifier) },
                        enabled = !state.isDeletingInvalidStickers,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        if (state.isDeletingInvalidStickers) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(stringResource(R.string.pack_detail_diagnostic_clean_cta), fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onDismissDiagnosticDialog() }) {
                    Text(stringResource(R.string.common_close), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    // Fullscreen Sticker Viewer
    if (fullscreenSticker != null && pack != null) {
        val sticker = fullscreenSticker!!
        val file = remember(sticker.filePath) {
            val f = File(sticker.filePath)
            if (f.isAbsolute && f.exists()) f else File(context.filesDir, sticker.filePath)
        }
        EmoteFullscreenViewer(
            name = sticker.emoteName,
            isAnimated = pack.isAnimated,
            model = if (file.exists()) file else sticker.filePath,
            onDismiss = { fullscreenSticker = null },
            fileSizeText = EmoteFullscreenViewerDefaults.formatFileSize(sticker.fileLength),
            emojis = sticker.emojis,
            onShareSticker = {
                val shareManager = (context.applicationContext as SevenTvApplication).container.stickerShareManager
                coroutineScope.launch {
                    when (val result = shareManager.prepareStickerForShare(sticker, isAnimated = pack.isAnimated)) {
                        is StickerResult.Success -> {
                            if (!shareManager.launchShare(context, result.data)) {
                                snackbarHostState.showSnackbar(context.getString(R.string.share_no_app))
                            }
                        }
                        is StickerResult.Failure -> {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.share_prepare_error_detail, result.error.toString())
                            )
                        }
                    }
                }
            },
            onCreateWithAudio = onCreateWithAudio?.let { cb ->
                { cb(sticker, pack.isAnimated) }
            }
        )
    }
    }

    if (externalPeekController == null) {
        EmotePeekHost(state = localPeekState) {
            screenBody()
        }
    } else {
        screenBody()
    }
}

@Composable
private fun PackStickerCell(
    sticker: PackSticker,
    isTrayIcon: Boolean = false,
    isDragged: Boolean = false,
    isReorderActive: Boolean = false,
    trayFlashAlpha: () -> Float = { 0f },
    issue: StickerIssue? = null,
    onClick: () -> Unit = {},
    onPreviewClick: () -> Unit = {},
    onDeleteClick: () -> Unit = {},
    onIssueClick: () -> Unit = {},
    onPeekStart: ((Rect) -> Unit)? = null,
    onPeekMove: ((Offset) -> Unit)? = null,
    onPeekRelease: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val file = remember(sticker.filePath) {
        val f = File(sticker.filePath)
        if (f.isAbsolute && f.exists()) f else File(context.filesDir, sticker.filePath)
    }

    val cardBorder = when {
        isDragged -> BorderStroke(
            width = 2.dp,
            brush = Brush.linearGradient(listOf(NeonFuchsia, ElectricCyan))
        )
        issue != null -> BorderStroke(1.5.dp, ErrorNeonRed)
        isTrayIcon -> BorderStroke(2.dp, SunsetYellow)
        isReorderActive -> BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f))
        else -> BorderStroke(1.dp, Color(0x35FFFFFF))
    }

    val containerColor = when {
        isDragged -> GlassGlowFuchsia.copy(alpha = 0.45f)
        issue != null -> ErrorNeonRed.copy(alpha = 0.2f)
        else -> GlassSurfaceCard
    }

    val cardModifier = Modifier
        .fillMaxWidth()
        .then(
            if (isDragged) {
                Modifier.shadow(
                    elevation = 18.dp,
                    shape = RoundedCornerShape(18.dp),
                    ambientColor = NeonFuchsia,
                    spotColor = ElectricCyan
                )
            } else {
                Modifier
            }
        )
        .let { base ->
            if (!isReorderActive && !isDragged && onPeekStart != null && onPeekMove != null && onPeekRelease != null) {
                base.emotePeekGesture(
                    key = sticker.id,
                    enabled = !isReorderActive && !isDragged,
                    onPeekStart = onPeekStart,
                    onPeekMove = onPeekMove,
                    onPeekRelease = onPeekRelease
                )
            } else {
                base
            }
        }
        .then(
            if (!isReorderActive) {
                Modifier.clickable {
                    if (issue != null) onIssueClick() else onClick()
                }
            } else {
                Modifier
            }
        )

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = cardBorder,
        modifier = cardModifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    drawContent()
                    val alpha = trayFlashAlpha()
                    if (alpha > 0f && isTrayIcon) {
                        drawRect(SunsetYellow.copy(alpha = 0.35f * alpha))
                    }
                }
        ) {

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val imageModifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .then(
                        if (!isReorderActive) {
                            Modifier.clickable(onClick = onPreviewClick)
                        } else {
                            Modifier
                        }
                    )
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(if (file.exists()) file else sticker.filePath)
                        .size(160, 160)
                        .memoryCacheKey(CoilSetup.packStickerPreviewCacheKey(sticker.id))
                        .crossfade(true)
                        .build(),
                    contentDescription = sticker.emoteName,
                    modifier = imageModifier
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = sticker.emoteName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (issue != null) {
                    Text(
                        text = issue.reason,
                        color = ErrorNeonRed,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 10.sp
                    )
                } else if (sticker.emojis.isNotEmpty()) {
                    Text(
                        text = sticker.emojis.joinToString(" "),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            if (issue != null) {
                Surface(
                    color = ErrorNeonRed,
                    shape = RoundedCornerShape(topStart = 16.dp, bottomEnd = 8.dp),
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Text(
                        text = stringResource(R.string.pack_detail_error_badge),
                        color = Color.White,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            } else if (isTrayIcon) {
                Surface(
                    shape = RoundedCornerShape(topStart = 16.dp, bottomEnd = 8.dp),
                    color = SunsetYellow.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, SunsetYellow),
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Text(
                        text = stringResource(R.string.pack_detail_tray_badge),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = SunsetYellow,
                        fontSize = 9.sp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            } else if (isReorderActive) {
                Surface(
                    shape = RoundedCornerShape(topStart = 16.dp, bottomEnd = 8.dp),
                    color = ElectricCyan.copy(alpha = 0.2f),
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Icon(
                        imageVector = Icons.Default.DragIndicator,
                        contentDescription = stringResource(R.string.pack_detail_drag_cd),
                        tint = ElectricCyan,
                        modifier = Modifier
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .size(13.dp)
                    )
                }
            } else {
                val providerColor = remember(sticker.provider) {
                    EmoteCardDefaults.providerColor(sticker.provider)
                }
                Surface(
                    shape = RoundedCornerShape(topStart = 16.dp, bottomEnd = 8.dp),
                    color = Color(0xB80F081D),
                    border = BorderStroke(0.5.dp, providerColor.copy(alpha = 0.7f)),
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Text(
                        text = sticker.provider.displayName,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = providerColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier
                    .size(24.dp)
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.pack_detail_delete_sticker_cd),
                    tint = ErrorNeonRed.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp)
                )
            }

            if (sticker.hasSound) {
                Surface(
                    shape = RoundedCornerShape(topStart = 8.dp, bottomEnd = 16.dp),
                    color = Color(0xCC0F081D),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = stringResource(R.string.pack_detail_sound_badge_cd),
                        tint = ElectricCyan,
                        modifier = Modifier
                            .padding(horizontal = 5.dp, vertical = 3.dp)
                            .size(12.dp)
                    )
                }
            }
        }
    }
}
