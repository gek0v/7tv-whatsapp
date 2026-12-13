package com.seventv.stickers.ui.packs

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.seventv.stickers.ui.theme.ElectricCyan
import com.seventv.stickers.ui.theme.NeonFuchsia
import com.seventv.stickers.ui.theme.NightDarkPurple
import com.seventv.stickers.ui.theme.GlassSurfaceBar
import com.seventv.stickers.ui.theme.GlassSurfaceCard
import com.seventv.stickers.ui.theme.GlassBorder
import com.seventv.stickers.ui.theme.RetroViolet
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.seventv.stickers.R
import com.seventv.stickers.core.domain.model.PackSticker
import com.seventv.stickers.ui.components.EmoteFullscreenViewer
import com.seventv.stickers.ui.components.EmoteFullscreenViewerDefaults
import com.seventv.stickers.ui.components.PackHeroCard
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import androidx.compose.material3.IconButton
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.seventv.stickers.core.updater.AppUpdateManager
import com.seventv.stickers.core.updater.SemVer
import com.seventv.stickers.core.updater.UpdateStatus
import com.seventv.stickers.ui.components.PackMenuAction
import com.seventv.stickers.ui.components.UpdateNotificationBanner
import com.seventv.stickers.ui.theme.SunsetYellow
import com.seventv.stickers.whatsapp.WhatsAppIntentHelper
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PacksScreen(
    viewModel: PacksViewModel,
    onNavigateToPackDetail: (String) -> Unit = {},
    onCreatePackClick: () -> Unit = {},
    updateManager: AppUpdateManager? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var pendingExportPackId by remember { mutableStateOf<String?>(null) }
    var fullscreenSticker by remember { mutableStateOf<PackSticker?>(null) }
    var fullscreenPackIsAnimated by remember { mutableStateOf(false) }

    val addPackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val validationError = result.data?.getStringExtra("validation_error")
        if (!validationError.isNullOrBlank()) {
            val userMsg = when {
                validationError.contains("handleStickerPackPreviewResult", ignoreCase = true) ->
                    context.getString(R.string.packs_wa_preview_invalid_default)
                else -> context.getString(R.string.packs_wa_preview_error, validationError)
            }
            coroutineScope.launch {
                snackbarHostState.showSnackbar(userMsg)
            }
        }
        pendingExportPackId?.let { packId ->
            if (result.resultCode == android.app.Activity.RESULT_OK && validationError.isNullOrBlank()) {
                viewModel.markPackSynced(packId)
                pendingExportPackId = null
                viewModel.onAdvanceExportQueue(context)
            } else {
                viewModel.syncWhitelist(context, packId)
                pendingExportPackId = null
                viewModel.onCancelExportQueue()
            }
        }
    }

    // Handle WhatsApp Export Events
    LaunchedEffect(state.exportEvent) {
        val event = state.exportEvent ?: return@LaunchedEffect
        when (event) {
            is WhatsAppExportEvent.LaunchIntent -> {
                pendingExportPackId = event.pack.identifier
                val intent = WhatsAppIntentHelper.createAddPackIntent(
                    packIdentifier = event.pack.identifier,
                    packName = event.pack.name,
                    context = context
                )
                try {
                    addPackLauncher.launch(intent)
                } catch (e: Exception) {
                    pendingExportPackId = null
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

    // Sync whitelist for all visible packs
    val loadedPackIds = (state.loadState as? PacksLoadState.Success)?.packs?.map { it.identifier }
    LaunchedEffect(loadedPackIds) {
        val ids = loadedPackIds ?: return@LaunchedEffect
        ids.forEach { packId ->
            viewModel.syncWhitelist(context, packId)
        }
    }

    // Handle user feedback messages
    LaunchedEffect(state.userFeedbackMessage) {
        val msg = state.userFeedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg.asString(context))
        viewModel.onClearFeedbackMessage()
    }

    val currentPacks = (state.loadState as? PacksLoadState.Success)?.packs.orEmpty()
    val updateState = updateManager?.state?.collectAsStateWithLifecycle()?.value

    BackHandler(enabled = state.isSelectionMode) {
        viewModel.onClearSelection()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (state.isSelectionMode) {
                                stringResource(R.string.packs_selected_count, state.selectedPackIds.size)
                            } else {
                                stringResource(R.string.packs_title)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!state.isSelectionMode) {
                            val count = currentPacks.size
                            Text(
                                text = pluralStringResource(R.plurals.packs_count, count, count),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    if (state.isSelectionMode) {
                        TextButton(
                            onClick = {
                                if (state.selectedPackIds.size == currentPacks.size) {
                                    viewModel.onClearSelection()
                                } else {
                                    viewModel.onSelectAllPacks()
                                }
                            }
                        ) {
                            Text(
                                text = stringResource(
                                    if (state.selectedPackIds.size == currentPacks.size) {
                                        R.string.packs_deselect_all
                                    } else {
                                        R.string.packs_select_all
                                    }
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(onClick = { viewModel.onToggleSelectionMode() }) {
                            Text(
                                text = stringResource(R.string.common_cancel),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        if (currentPacks.isNotEmpty()) {
                            TextButton(onClick = { viewModel.onToggleSelectionMode() }) {
                                Text(
                                    text = stringResource(R.string.packs_select_mode),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (updateManager != null) {
                            val hasUpdateBadge = when (val status = updateState?.status) {
                                is UpdateStatus.Available -> SemVer.isUpdateAvailable(
                                    updateState.currentVersion,
                                    status.info.latestVersion
                                )
                                is UpdateStatus.ReadyToInstall -> SemVer.isUpdateAvailable(
                                    updateState.currentVersion,
                                    status.info.latestVersion
                                )
                                else -> false
                            }
                            IconButton(onClick = { updateManager.openSettingsDialog() }) {
                                BadgedBox(
                                    badge = {
                                        if (hasUpdateBadge) {
                                            Badge(containerColor = SunsetYellow)
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SystemUpdate,
                                        contentDescription = stringResource(R.string.packs_updates_cd)
                                    )
                                }
                            }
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
        floatingActionButton = {
            if (!state.isSelectionMode) {
                ExtendedFloatingActionButton(
                    onClick = onCreatePackClick,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.packs_create_cd), fontWeight = FontWeight.Bold) },
                    shape = RoundedCornerShape(20.dp),
                    containerColor = ElectricCyan,
                    contentColor = NightDarkPurple
                )
            }
        },
        bottomBar = {
            if (state.isSelectionMode) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = GlassSurfaceBar,
                    border = BorderStroke(1.dp, GlassBorder),
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { viewModel.onOpenBulkDeleteDialog() },
                            enabled = state.selectedPackIds.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            ),
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.packs_batch_delete, state.selectedPackIds.size),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (state.selectedPackIds.size >= 2) {
                            Button(
                                onClick = { viewModel.onOpenMergeDialog() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Text(
                                    stringResource(R.string.packs_batch_merge, state.selectedPackIds.size),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Button(
                            onClick = { viewModel.onStartBatchWhatsAppExport(context) },
                            enabled = state.selectedPackIds.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            ),
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Text(
                                stringResource(R.string.packs_batch_add_wa, state.selectedPackIds.size),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (updateManager != null) {
                UpdateNotificationBanner(
                    updateManager = updateManager,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
            when (val load = state.loadState) {
                is PacksLoadState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
                is PacksLoadState.Error -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = load.message.asString(),
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                is PacksLoadState.Success -> {
                    if (load.packs.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Card(
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = GlassSurfaceCard
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    Brush.horizontalGradient(
                                        listOf(
                                            ElectricCyan.copy(alpha = 0.35f),
                                            NeonFuchsia.copy(alpha = 0.35f)
                                        )
                                    )
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(CircleShape)
                                            .background(RetroViolet.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Folder,
                                            contentDescription = null,
                                            tint = RetroViolet,
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = stringResource(R.string.packs_empty_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = stringResource(R.string.packs_empty_subtitle),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(20.dp))
                                    Button(
                                        onClick = onCreatePackClick,
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ElectricCyan,
                                            contentColor = NightDarkPurple
                                        )
                                    ) {
                                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(stringResource(R.string.packs_empty_cta), fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = if (state.isSelectionMode) 100.dp else 88.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(load.packs, key = { it.identifier }) { pack ->
                                if (state.isSelectionMode) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.onTogglePackSelection(pack.identifier) },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = pack.identifier in state.selectedPackIds,
                                            onCheckedChange = { viewModel.onTogglePackSelection(pack.identifier) },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = MaterialTheme.colorScheme.primary,
                                                checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                                                uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        PackHeroCard(
                                            pack = pack,
                                            stickers = pack.stickers,
                                            onExportToWhatsApp = { viewModel.onAddPackToWhatsApp(context, pack) },
                                            onPackClick = { viewModel.onTogglePackSelection(pack.identifier) },
                                            onMenuAction = { action ->
                                                when (action) {
                                                    PackMenuAction.RENAME -> viewModel.onOpenRenameDialog(pack)
                                                    PackMenuAction.DUPLICATE -> viewModel.onOpenDuplicateDialog(pack)
                                                    PackMenuAction.DELETE -> viewModel.onOpenDeleteDialog(pack)
                                                }
                                            },
                                            onStickerClick = { sticker ->
                                                fullscreenSticker = sticker
                                                fullscreenPackIsAnimated = pack.isAnimated
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                } else {
                                    PackHeroCard(
                                        pack = pack,
                                        stickers = pack.stickers,
                                        onExportToWhatsApp = { viewModel.onAddPackToWhatsApp(context, pack) },
                                        onPackClick = { onNavigateToPackDetail(pack.identifier) },
                                        onMenuAction = { action ->
                                            when (action) {
                                                PackMenuAction.RENAME -> viewModel.onOpenRenameDialog(pack)
                                                PackMenuAction.DUPLICATE -> viewModel.onOpenDuplicateDialog(pack)
                                                PackMenuAction.DELETE -> viewModel.onOpenDeleteDialog(pack)
                                            }
                                        },
                                        onStickerClick = { sticker ->
                                            fullscreenSticker = sticker
                                            fullscreenPackIsAnimated = pack.isAnimated
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    // Merge Confirmation Dialog
    if (state.isMergeDialogOpen && state.selectedPackIds.size >= 2) {
        val currentPacksList = (state.loadState as? PacksLoadState.Success)?.packs.orEmpty()
        val selectedPacks = currentPacksList.filter { it.identifier in state.selectedPackIds }
        val totalStickers = selectedPacks.sumOf { it.stickers.size }
        val expectedPacksCount = (totalStickers + 29) / 30
        var baseName by remember(state.selectedPackIds) {
            mutableStateOf(selectedPacks.firstOrNull()?.name ?: context.getString(R.string.packs_merge_default_name))
        }

        AlertDialog(
            onDismissRequest = {
                if (!state.isMergingPacks) viewModel.onDismissMergeDialog()
            },
            title = {
                Text(
                    text = stringResource(R.string.packs_merge_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    val repackHint = if (expectedPacksCount == 1) {
                        stringResource(R.string.packs_merge_single_pack_hint)
                    } else {
                        stringResource(R.string.packs_merge_multi_pack_hint, expectedPacksCount)
                    }
                    Text(
                        text = stringResource(
                            R.string.packs_merge_dialog_body,
                            selectedPacks.size,
                            totalStickers,
                            repackHint
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.packs_merge_name_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = baseName,
                        onValueChange = { baseName = it },
                        singleLine = true,
                        enabled = !state.isMergingPacks,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (state.isMergingPacks) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.packs_merging_overlay),
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (baseName.isNotBlank() && !state.isMergingPacks) {
                            viewModel.onConfirmMergePacks(baseName)
                        }
                    },
                    enabled = baseName.isNotBlank() && !state.isMergingPacks,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(stringResource(R.string.packs_merge_confirm), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                if (!state.isMergingPacks) {
                    TextButton(onClick = { viewModel.onDismissMergeDialog() }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    // Single Delete Confirmation Dialog
    if (state.isDeleteConfirmDialogOpen && state.packToDelete != null) {
        val pack = state.packToDelete!!
        AlertDialog(
            onDismissRequest = { viewModel.onDismissDeleteDialog() },
            title = {
                Text(
                    text = stringResource(R.string.packs_delete_single_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.packs_delete_single_message, pack.name, pack.stickers.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.onConfirmDeletePack() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.common_delete), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onDismissDeleteDialog() }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    // Bulk Delete Confirmation Dialog
    if (state.isBulkDeleteConfirmDialogOpen && state.selectedPackIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { viewModel.onDismissBulkDeleteDialog() },
            title = {
                Text(
                    text = stringResource(R.string.packs_delete_multi_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.packs_delete_multi_message, state.selectedPackIds.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.onConfirmBulkDelete() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.packs_delete_all_confirm), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onDismissBulkDeleteDialog() }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    // Rename Pack Dialog
    if (state.isRenameDialogOpen && state.packToRename != null) {
        val pack = state.packToRename!!
        var newName by remember(pack.identifier) { mutableStateOf(pack.name) }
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

    // Duplicate Pack Dialog
    if (state.isDuplicateDialogOpen && state.packToDuplicate != null) {
        val pack = state.packToDuplicate!!
        var duplicateName by remember(pack.identifier) {
            mutableStateOf(context.getString(R.string.packs_duplicate_suffix, pack.name))
        }
        AlertDialog(
            onDismissRequest = { viewModel.onDismissDuplicateDialog() },
            title = {
                Text(
                    text = stringResource(R.string.packs_duplicate_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.packs_duplicate_prompt),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = duplicateName,
                        onValueChange = { duplicateName = it },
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
                        if (duplicateName.isNotBlank()) {
                            viewModel.onConfirmDuplicatePack(duplicateName)
                        }
                    },
                    enabled = duplicateName.isNotBlank()
                ) {
                    Text(stringResource(R.string.common_duplicate), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onDismissDuplicateDialog() }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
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
                    text = stringResource(R.string.packs_wa_standard_missing_body),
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

    // Fullscreen Sticker Viewer
    if (fullscreenSticker != null) {
        val sticker = fullscreenSticker!!
        val file = remember(sticker.filePath) {
            val f = File(sticker.filePath)
            if (f.isAbsolute && f.exists()) f else File(context.filesDir, sticker.filePath)
        }
        EmoteFullscreenViewer(
            name = sticker.emoteName,
            isAnimated = fullscreenPackIsAnimated,
            model = if (file.exists()) file else sticker.filePath,
            onDismiss = { fullscreenSticker = null },
            fileSizeText = EmoteFullscreenViewerDefaults.formatFileSize(sticker.fileLength),
            emojis = sticker.emojis
        )
    }
}
