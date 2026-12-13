package com.seventv.stickers.ui.channel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.seventv.stickers.R
import com.seventv.stickers.SevenTvApplication
import com.seventv.stickers.core.common.result.StickerResult
import com.seventv.stickers.core.network.model.ChannelEmoteSetSummary
import com.seventv.stickers.core.network.model.SevenTvEmote
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalHapticFeedback
import com.seventv.stickers.ui.components.CoilSetup
import com.seventv.stickers.ui.components.EmotePeekAction
import com.seventv.stickers.ui.components.EmotePeekHost
import com.seventv.stickers.ui.components.EmotePeekPayload
import com.seventv.stickers.ui.components.LocalEmotePeekController
import com.seventv.stickers.ui.components.rememberEmotePeekState
import com.seventv.stickers.ui.theme.ElectricCyan
import com.seventv.stickers.ui.theme.NeonFuchsia
import com.seventv.stickers.ui.theme.SunsetYellow
import com.seventv.stickers.ui.theme.WhatsAppGlow
import com.seventv.stickers.ui.components.AddToExistingPackDialog
import com.seventv.stickers.ui.components.DockedDraftPill
import com.seventv.stickers.ui.components.DraftBottomSheet
import com.seventv.stickers.ui.components.EmoteCard
import com.seventv.stickers.ui.components.EmoteFullscreenViewer
import kotlinx.coroutines.launch

@Composable
fun ChannelScreen(
    viewModel: ChannelViewModel,
    onNavigateToPacks: () -> Unit = {},
    onCreateWithAudio: ((SevenTvEmote) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var draftPackName by remember { mutableStateOf(context.getString(R.string.channel_default_pack_name)) }
    var showDraftSheet by remember { mutableStateOf(false) }
    var previewEmote by remember { mutableStateOf<SevenTvEmote?>(null) }
    var isSharingSticker by remember { mutableStateOf(false) }
    val externalPeekController = LocalEmotePeekController.current
    val localPeekState = rememberEmotePeekState()
    val peekState = externalPeekController ?: localPeekState
    val haptic = LocalHapticFeedback.current

    val shareEmote: (SevenTvEmote) -> Unit = { emote ->
        coroutineScope.launch {
            if (isSharingSticker) return@launch
            isSharingSticker = true
            val preparingJob = coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    message = context.getString(R.string.share_preparing),
                    duration = SnackbarDuration.Short
                )
            }
            try {
                val shareManager = (context.applicationContext as SevenTvApplication).container.stickerShareManager
                when (val result = shareManager.prepareEmoteForShare(emote)) {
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
                        snackbarHostState.showSnackbar(context.getString(R.string.share_prepare_error))
                    }
                }
            } catch (e: Exception) {
                preparingJob.cancel()
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(context.getString(R.string.share_failed, e.message ?: ""))
            } finally {
                isSharingSticker = false
            }
        }
    }

    LaunchedEffect(state.importState) {
        val import = state.importState
        if (import is ChannelImportState.Success) {
            snackbarHostState.showSnackbar(
                context.getString(R.string.channel_import_success, import.createdPacks.size)
            )
        } else if (import is ChannelImportState.Error) {
            snackbarHostState.showSnackbar(import.message.asString(context))
        }
    }

    LaunchedEffect(state.addToPackSuccessMessage, state.addToPackErrorMessage) {
        state.addToPackSuccessMessage?.let { msg ->
            val result = snackbarHostState.showSnackbar(
                message = msg.asString(context),
                actionLabel = context.getString(R.string.common_view_packs),
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                onNavigateToPacks()
            }
            viewModel.onClearAddToPackMessages()
        }
        state.addToPackErrorMessage?.let { err ->
            snackbarHostState.showSnackbar(
                message = err.asString(context),
                duration = SnackbarDuration.Short
            )
            viewModel.onClearAddToPackMessages()
        }
    }

    val screenBody: @Composable () -> Unit = {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(modifier = Modifier.height(16.dp))

                // Top Channel Search using glassmorphism and cyan border
                Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                    color = com.seventv.stickers.ui.theme.GlassSurfaceDark,
                    border = BorderStroke(1.dp, com.seventv.stickers.ui.theme.GlassBorderCyan),
                    shadowElevation = 8.dp,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextField(
                        value = state.query,
                        onValueChange = viewModel::onQueryChanged,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.channel_search_hint),
                                style = MaterialTheme.typography.bodyLarge,
                                color = com.seventv.stickers.ui.theme.DarkOnSurfaceVariant.copy(alpha = 0.7f)
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = stringResource(R.string.channel_cd_search),
                                tint = com.seventv.stickers.ui.theme.ElectricCyan
                            )
                        },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onQueryChanged("") }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.search_cd_clear),
                                        tint = com.seventv.stickers.ui.theme.NeonFuchsia
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { viewModel.onSearchStreamer() }),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            cursorColor = com.seventv.stickers.ui.theme.ElectricCyan
                        ),
                        textStyle = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = { viewModel.onSearchStreamer() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = com.seventv.stickers.ui.theme.ElectricCyan,
                        contentColor = Color(0xFF0F081D)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.channel_cd_search),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Dynamic Load State Content
                when (val load = state.loadState) {
                    is ChannelLoadState.Idle -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(64.dp)
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.channel_idle_prompt),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    is ChannelLoadState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.channel_loading_query, load.query),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    is ChannelLoadState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(64.dp)
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = load.message.asString(),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    onClick = { viewModel.onSearchStreamer() },
                                    shape = MaterialTheme.shapes.medium,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    )
                                ) {
                                    Text(stringResource(R.string.common_retry))
                                }
                            }
                        }
                    }

                    is ChannelLoadState.Success -> {
                        ChannelContent(
                            streamerName = load.streamerName,
                            avatarUrl = load.avatarUrl,
                            availableSets = load.availableSets,
                            currentSetId = load.currentSetId,
                            currentSetName = load.emoteSet.name,
                            isLoadingSet = load.isLoadingSet,
                            totalEmotes = load.allEmotes.size,
                            filteredEmotes = state.filteredEmotes,
                            selectedEmoteIds = state.selectedEmoteIds,
                            activeFilter = state.activeFilter,
                            activeProviderFilter = state.activeProviderFilter,
                            emotesByProvider = load.emotesByProvider,
                            draftEmotes = state.draftEmotes,
                            draftEmoteIds = state.draftEmoteIds,
                            onFilterSelected = viewModel::onFilterSelected,
                            onProviderFilterSelected = viewModel::onProviderFilterSelected,
                            onSelectEmoteSet = viewModel::onSelectEmoteSet,
                            onToggleSelectEmote = viewModel::onToggleSelectEmote,
                            onToggleDraftEmote = viewModel::onToggleDraftEmote,
                            onSelectAll = viewModel::onSelectAllEmotes,
                            onDeselectAll = viewModel::onDeselectAllEmotes,
                            onImportFullChannel = { viewModel.onStartChannelImport(useOnlySelected = false) },
                            onImportSelected = { viewModel.onStartChannelImport(useOnlySelected = true) },
                            onPreviewEmote = { previewEmote = it },
                            isPeekActive = peekState.isActive,
                            onPeekEmote = { emote, bounds ->
                                val isInDraft = emote.id in state.draftEmoteIds
                                peekState.show(
                                    EmotePeekPayload(
                                        id = emote.id,
                                        name = emote.name,
                                        isAnimated = emote.isAnimated,
                                        imageModel = emote.bestAssetUrl.ifBlank { emote.previewUrl },
                                        placeholderCacheKey = CoilSetup.emotePreviewCacheKey(emote.id),
                                        sourceLabel = load.streamerName,
                                        sourceBoundsInRoot = bounds,
                                        actions = listOf(
                                            EmotePeekAction(
                                                id = "draft",
                                                label = context.getString(
                                                    if (isInDraft) R.string.peek_in_draft else R.string.common_draft
                                                ),
                                                icon = if (isInDraft) Icons.Default.Check else Icons.Default.Add,
                                                accentColor = WhatsAppGlow,
                                                isActive = isInDraft,
                                                onClick = { viewModel.onToggleDraftEmote(emote) }
                                            ),
                                            EmotePeekAction(
                                                id = "inspect",
                                                label = context.getString(R.string.common_inspect),
                                                icon = Icons.Default.ZoomIn,
                                                accentColor = ElectricCyan,
                                                onClick = { previewEmote = emote }
                                            ),
                                            EmotePeekAction(
                                                id = "share",
                                                label = context.getString(R.string.common_share),
                                                icon = Icons.Default.Share,
                                                accentColor = NeonFuchsia,
                                                onClick = { shareEmote(emote) }
                                            ),
                                            if (onCreateWithAudio != null) {
                                                EmotePeekAction(
                                                    id = "audio",
                                                    label = context.getString(R.string.common_audio),
                                                    icon = Icons.Default.MusicNote,
                                                    accentColor = SunsetYellow,
                                                    onClick = { onCreateWithAudio(emote) }
                                                )
                                            } else null
                                        ).filterNotNull()
                                    )
                                )
                            },
                            onPeekMove = { pos -> peekState.updatePointer(pos) },
                            onPeekRelease = { peekState.onRelease(haptic) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Continuous Docked Draft Pill
            DockedDraftPill(
                draftEmotes = state.draftEmotes,
                onClickReview = { showDraftSheet = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
            )

            // Draft Bottom Sheet for channel emotes
            if (showDraftSheet) {
                DraftBottomSheet(
                    draftEmotes = state.draftEmotes,
                    packName = draftPackName,
                    onPackNameChanged = { draftPackName = it },
                    onRemoveEmote = { viewModel.onToggleDraftEmote(it) },
                    onCreatePack = {
                        viewModel.onCreatePackFromDraft(draftPackName)
                        showDraftSheet = false
                    },
                    onAddToExistingPack = {
                        showDraftSheet = false
                        viewModel.onOpenAddToExistingPackDialog(state.draftEmotes)
                    },
                    onDismiss = { showDraftSheet = false }
                )
            }

            // Add to Existing Pack Dialog
            if (state.isAddToExistingPackDialogOpen) {
                AddToExistingPackDialog(
                    packs = state.existingPacks,
                    emotesToAdd = state.emotesToAddToPack,
                    onSelectPack = { pack ->
                        viewModel.onAddEmotesToPack(pack.identifier)
                    },
                    onDismiss = viewModel::onDismissAddToExistingPackDialog
                )
            }

            // Adding to Pack Progress Overlay
            if (state.isAddingToPack) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 6.dp,
                            modifier = Modifier.padding(32.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.explore_adding_pack_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.explore_adding_pack_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Fullscreen Emote Viewer
            if (previewEmote != null) {
                val emote = previewEmote!!
                val isInDraft = emote.id in state.draftEmoteIds
                EmoteFullscreenViewer(
                    name = emote.name,
                    isAnimated = emote.isAnimated,
                    model = emote.bestAssetUrl,
                    onDismiss = { previewEmote = null },
                    isInDraft = isInDraft,
                    onToggleDraft = { viewModel.onToggleDraftEmote(emote) },
                    onShareSticker = { shareEmote(emote) },
                    isSharingSticker = isSharingSticker,
                    onCreateWithAudio = onCreateWithAudio?.let { cb -> { cb(emote) } }
                )
            }
        }
    }

    // Split Confirmation Modal with Vaporwave & Glassmorphism styling
    val importState = state.importState
    if (importState is ChannelImportState.Confirming) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissImportConfirmation,
            containerColor = Color(0xF2160D2E),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
            modifier = Modifier.border(
                1.5.dp,
                androidx.compose.ui.graphics.Brush.horizontalGradient(
                    listOf(
                        com.seventv.stickers.ui.theme.ElectricCyan,
                        com.seventv.stickers.ui.theme.NeonFuchsia
                    )
                ),
                androidx.compose.foundation.shape.RoundedCornerShape(26.dp)
            ),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.channel_split_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        color = com.seventv.stickers.ui.theme.ElectricCyan
                    )
                }
            },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.channel_split_description, importState.splitPlans.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = com.seventv.stickers.ui.theme.DarkOnSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyColumn(modifier = Modifier.height(180.dp)) {
                        items(importState.splitPlans) { plan ->
                            Surface(
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                color = Color(0x351F1435),
                                border = BorderStroke(1.dp, Color(0x4001CDFE)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "• ${plan.packName}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Surface(
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                                        color = if (plan.isAnimated) Color(0x30FF71CE) else Color(0x3001CDFE),
                                        border = BorderStroke(
                                            0.5.dp,
                                            if (plan.isAnimated) com.seventv.stickers.ui.theme.NeonFuchsia.copy(alpha = 0.6f) else com.seventv.stickers.ui.theme.ElectricCyan.copy(alpha = 0.6f)
                                        )
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.channel_split_plan_count,
                                                plan.emotes.size,
                                                stringResource(if (plan.isAnimated) R.string.common_animated else R.string.common_static)
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                            color = if (plan.isAnimated) com.seventv.stickers.ui.theme.NeonFuchsia else com.seventv.stickers.ui.theme.ElectricCyan,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.onConfirmImport(importState.splitPlans) },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = com.seventv.stickers.ui.theme.WhatsAppGlow,
                        contentColor = Color(0xFF0F081D)
                    )
                ) {
                    Text(
                        text = stringResource(R.string.channel_split_confirm_cta),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissImportConfirmation) {
                    Text(
                        text = stringResource(R.string.common_cancel),
                        color = com.seventv.stickers.ui.theme.DarkOnSurfaceVariant
                    )
                }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChannelContent(
    streamerName: String,
    avatarUrl: String?,
    availableSets: List<ChannelEmoteSetSummary>,
    currentSetId: String,
    currentSetName: String,
    isLoadingSet: Boolean,
    totalEmotes: Int,
    filteredEmotes: List<SevenTvEmote>,
    selectedEmoteIds: Set<String>,
    activeFilter: ChannelFilter,
    activeProviderFilter: ChannelProviderFilter,
    emotesByProvider: Map<com.seventv.stickers.core.network.model.EmoteProvider, List<SevenTvEmote>>,
    draftEmotes: List<SevenTvEmote>,
    draftEmoteIds: Set<String> = emptySet(),
    onFilterSelected: (ChannelFilter) -> Unit,
    onProviderFilterSelected: (ChannelProviderFilter) -> Unit,
    onSelectEmoteSet: (String) -> Unit,
    onToggleSelectEmote: (String) -> Unit,
    onToggleDraftEmote: (SevenTvEmote) -> Unit,
    onSelectAll: () -> Unit,
    onDeselectAll: () -> Unit,
    onImportFullChannel: () -> Unit,
    onImportSelected: () -> Unit,
    onPreviewEmote: (SevenTvEmote) -> Unit = {},
    isPeekActive: Boolean = false,
    onPeekEmote: (SevenTvEmote, Rect) -> Unit = { _, _ -> },
    onPeekMove: (Offset) -> Unit = {},
    onPeekRelease: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        // Channel Hero Header Card with retro halo and glassmorphic finish
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = com.seventv.stickers.ui.theme.GlassSurfaceCard
            ),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
            border = BorderStroke(
                1.5.dp,
                androidx.compose.ui.graphics.Brush.horizontalGradient(
                    listOf(
                        com.seventv.stickers.ui.theme.ElectricCyan,
                        com.seventv.stickers.ui.theme.RetroViolet,
                        com.seventv.stickers.ui.theme.NeonFuchsia
                    )
                )
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(56.dp),
                    shape = CircleShape,
                    color = Color(0x3501CDFE),
                    border = BorderStroke(
                        2.5.dp,
                        androidx.compose.ui.graphics.Brush.sweepGradient(
                            listOf(
                                com.seventv.stickers.ui.theme.ElectricCyan,
                                com.seventv.stickers.ui.theme.NeonFuchsia,
                                com.seventv.stickers.ui.theme.SunsetYellow,
                                com.seventv.stickers.ui.theme.ElectricCyan
                            )
                        )
                    )
                ) {
                    if (!avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = avatarUrl,
                            contentDescription = streamerName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = streamerName.take(1).uppercase(),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                color = com.seventv.stickers.ui.theme.ElectricCyan
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = streamerName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    val providerSummary = remember(emotesByProvider) {
                        emotesByProvider.filterValues { it.isNotEmpty() }
                            .map { (p, list) -> "${list.size} ${p.displayName}" }
                            .joinToString(" • ")
                    }
                    if (providerSummary.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = providerSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = com.seventv.stickers.ui.theme.DarkOnSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                        color = Color(0x3501CDFE),
                        border = BorderStroke(
                            1.dp,
                            com.seventv.stickers.ui.theme.ElectricCyan.copy(alpha = 0.6f)
                        )
                    ) {
                        Text(
                            text = if (availableSets.size > 1) {
                                stringResource(
                                    R.string.channel_sets_and_emotes_summary,
                                    availableSets.size,
                                    totalEmotes
                                )
                            } else {
                                stringResource(R.string.channel_emotes_available, totalEmotes)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            color = com.seventv.stickers.ui.theme.ElectricCyan,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        // Available Emote Sets (Packs) Selector
        if (availableSets.size > 1) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.channel_available_sets_title, availableSets.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(availableSets, key = { it.id }) { packSummary ->
                    val isSelected = packSummary.id == currentSetId
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectEmoteSet(packSummary.id) },
                        label = {
                            Text(
                                text = "${packSummary.name} (${packSummary.emoteCount})",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = if (packSummary.isActive) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = stringResource(R.string.channel_active_badge),
                                    modifier = Modifier.size(16.dp),
                                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                                )
                            }
                        } else null,
                        shape = MaterialTheme.shapes.medium,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            labelColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Provider Filter Chips (Todos, 7TV, BetterTTV, FrankerFaceZ, Twitch)
        if (emotesByProvider.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(ChannelProviderFilter.entries) { filter ->
                    val isSelected = activeProviderFilter == filter
                    val count = if (filter == ChannelProviderFilter.ALL) {
                        totalEmotes
                    } else {
                        emotesByProvider[filter.provider]?.size ?: 0
                    }
                    val badgeColor = filter.provider?.let { com.seventv.stickers.ui.components.EmoteCardDefaults.providerColor(it) }
                        ?: com.seventv.stickers.ui.theme.ElectricCyan

                    FilterChip(
                        selected = isSelected,
                        onClick = { onProviderFilterSelected(filter) },
                        label = {
                            val label = filter.displayNameRes?.let { stringResource(it) } ?: filter.displayName
                            Text(
                                text = "$label ($count)",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, if (isSelected) badgeColor else Color(0x35FFFFFF)),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = badgeColor.copy(alpha = 0.25f),
                            selectedLabelColor = badgeColor,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            labelColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
            }
        }

        // Primary Button "Importar Canal Completo" / "Importar Pack"
        val importButtonLabel = if (availableSets.size > 1) {
            stringResource(R.string.channel_import_set, currentSetName, totalEmotes)
        } else {
            stringResource(R.string.channel_import_full_channel, totalEmotes)
        }

        Button(
            onClick = onImportFullChannel,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary
            )
        ) {
            Icon(
                imageVector = Icons.Default.Download,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = importButtonLabel,
                style = MaterialTheme.typography.labelLarge
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Category Tabs using M3 PrimaryTabRow
        val tabs = listOf(
            ChannelFilter.ALL to stringResource(R.string.filter_all),
            ChannelFilter.ANIMATED to stringResource(R.string.filter_animated),
            ChannelFilter.STATIC to stringResource(R.string.filter_static)
        )
        val selectedTabIndex = tabs.indexOfFirst { it.first == activeFilter }.coerceAtLeast(0)

        PrimaryTabRow(
            selectedTabIndex = selectedTabIndex,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth()
        ) {
            tabs.forEachIndexed { index, (filter, label) ->
                Tab(
                    selected = selectedTabIndex == index,
                    onClick = { onFilterSelected(filter) },
                    text = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selectedTabIndex == index) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                )
            }
        }

        if (isLoadingSet) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.channel_loading_set, currentSetName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            // Selection Actions Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (selectedEmoteIds.isEmpty()) {
                        stringResource(R.string.channel_showing_filtered, filteredEmotes.size)
                    } else {
                        stringResource(R.string.packs_selected_count, selectedEmoteIds.size)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row {
                    TextButton(onClick = onSelectAll) {
                        Text(
                            text = stringResource(R.string.common_all),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (selectedEmoteIds.isNotEmpty()) {
                        TextButton(onClick = onDeselectAll) {
                            Text(
                                text = stringResource(R.string.common_clear),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onImportSelected) {
                            Text(
                                text = stringResource(R.string.channel_import_selected, selectedEmoteIds.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
            }

            // Emotes Grid using EmoteCard
            if (filteredEmotes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.explore_empty_filter),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyVerticalGrid(
                    userScrollEnabled = !isPeekActive,
                    columns = GridCells.Adaptive(minSize = 100.dp),
                    contentPadding = PaddingValues(
                        top = 4.dp,
                        bottom = if (draftEmotes.isNotEmpty()) 100.dp else 16.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    items(filteredEmotes, key = { "${it.provider.name}:${it.id}" }) { emote ->
                        val isSelected = selectedEmoteIds.contains(emote.id)
                        val isInDraft = emote.id in draftEmoteIds
                        EmoteCard(
                            emote = emote,
                            isInDraft = isInDraft,
                            onToggleDraft = { onToggleDraftEmote(emote) },
                            modifier = if (isSelected) {
                                Modifier.border(2.dp, MaterialTheme.colorScheme.tertiary, MaterialTheme.shapes.medium)
                            } else {
                                Modifier
                            },
                            onClick = { onToggleSelectEmote(emote.id) },
                            onPreviewClick = { onPreviewEmote(emote) },
                            onPeekStart = { bounds -> onPeekEmote(emote, bounds) },
                            onPeekMove = onPeekMove,
                            onPeekRelease = onPeekRelease
                        )
                    }
                }
            }
        }
    }
}
