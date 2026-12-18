package com.seventv.stickers.ui.packs

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.seventv.stickers.R
import com.seventv.stickers.core.common.text.UiText
import com.seventv.stickers.core.domain.model.StickerPack
import com.seventv.stickers.data.repository.StickerPackRepository
import com.seventv.stickers.ui.components.ChatSimulatorMode
import com.seventv.stickers.whatsapp.WhatsAppIntentHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.seventv.stickers.core.domain.validator.StickerPackInspector
import java.io.File

class PacksViewModel(
    private val stickerPackRepository: StickerPackRepository,
    private val sevenTvRepository: com.seventv.stickers.data.repository.SevenTvRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(PacksUiState())
    val uiState: StateFlow<PacksUiState> = _uiState.asStateFlow()

    init {
        observePacks()
    }

    private fun observePacks() {
        viewModelScope.launch {
            stickerPackRepository.observeAllPacks()
                .catch { e ->
                    _uiState.update {
                        it.copy(
                            loadState = PacksLoadState.Error(
                                e.message?.let { msg -> UiText.DynamicString(msg) }
                                    ?: UiText.StringResource(R.string.packs_error_loading)
                            )
                        )
                    }
                }
                .collect { packs ->
                    _uiState.update { current ->
                        val updatedDetail = if (!current.isDraggingSticker && current.selectedPackDetail != null) {
                            packs.find { it.identifier == current.selectedPackDetail.identifier }
                        } else null
                        val effectiveDetail = if (current.isDraggingSticker) current.selectedPackDetail else (updatedDetail ?: current.selectedPackDetail)
                        val report = if (updatedDetail != null) StickerPackInspector.inspect(updatedDetail) else current.packDiagnosticReport
                        val issues = if (updatedDetail != null && report != null) report.issues.associateBy { it.stickerId } else current.stickerIssues
                        current.copy(
                            loadState = PacksLoadState.Success(packs),
                            selectedPackDetail = effectiveDetail,
                            packDiagnosticReport = report,
                            stickerIssues = issues
                        )
                    }
                }
        }
    }

    fun onSelectPackDetail(packIdentifier: String) {
        val currentPacks = (_uiState.value.loadState as? PacksLoadState.Success)?.packs
        val pack = currentPacks?.find { it.identifier == packIdentifier }
        if (pack != null) {
            val report = StickerPackInspector.inspect(pack)
            _uiState.update {
                it.copy(
                    selectedPackDetail = pack,
                    packDiagnosticReport = report,
                    stickerIssues = report.issues.associateBy { issue -> issue.stickerId }
                )
            }
        } else {
            viewModelScope.launch {
                val result = stickerPackRepository.getPack(packIdentifier)
                if (result is com.seventv.stickers.core.common.result.StickerResult.Success) {
                    val loaded = result.data
                    val report = StickerPackInspector.inspect(loaded)
                    _uiState.update {
                        it.copy(
                            selectedPackDetail = loaded,
                            packDiagnosticReport = report,
                            stickerIssues = report.issues.associateBy { issue -> issue.stickerId }
                        )
                    }
                }
            }
        }
    }

    fun onClearSelectedPackDetail() {
        _uiState.update {
            it.copy(
                selectedPackDetail = null,
                packDiagnosticReport = null,
                stickerIssues = emptyMap(),
                isDiagnosticDialogOpen = false,
                isReorderMode = false,
                isDraggingSticker = false
            )
        }
    }

    fun onSetChatSimulatorMode(mode: ChatSimulatorMode) {
        _uiState.update { it.copy(chatSimulatorMode = mode) }
    }

    // --- Diagnostics & WhatsApp Validation ---
    fun onOpenDiagnosticDialog() {
        val detail = _uiState.value.selectedPackDetail
        if (detail != null) {
            val report = StickerPackInspector.inspect(detail)
            _uiState.update {
                it.copy(
                    packDiagnosticReport = report,
                    stickerIssues = report.issues.associateBy { issue -> issue.stickerId },
                    isDiagnosticDialogOpen = true
                )
            }
        } else {
            _uiState.update { it.copy(isDiagnosticDialogOpen = true) }
        }
    }

    fun onDismissDiagnosticDialog() {
        _uiState.update { it.copy(isDiagnosticDialogOpen = false) }
    }

    fun onWhatsAppPreviewValidationFailed(packId: String) {
        val pack = _uiState.value.selectedPackDetail
        if (pack != null && pack.identifier == packId) {
            val report = StickerPackInspector.inspect(pack)
            _uiState.update {
                it.copy(
                    packDiagnosticReport = report,
                    stickerIssues = report.issues.associateBy { issue -> issue.stickerId },
                    isDiagnosticDialogOpen = true
                )
            }
        } else {
            viewModelScope.launch {
                val res = stickerPackRepository.getPack(packId)
                if (res is com.seventv.stickers.core.common.result.StickerResult.Success) {
                    val report = StickerPackInspector.inspect(res.data)
                    _uiState.update {
                        it.copy(
                            selectedPackDetail = res.data,
                            packDiagnosticReport = report,
                            stickerIssues = report.issues.associateBy { issue -> issue.stickerId },
                            isDiagnosticDialogOpen = true
                        )
                    }
                }
            }
        }
    }

    fun onDeleteInvalidStickers(packIdentifier: String) {
        val report = _uiState.value.packDiagnosticReport ?: return
        val invalidStickerIds = report.issues.map { it.stickerId }.distinct()
        if (invalidStickerIds.isEmpty()) {
            _uiState.update { it.copy(isDiagnosticDialogOpen = false) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isDeletingInvalidStickers = true) }
            var deletedCount = 0
            for (stickerId in invalidStickerIds) {
                val res = stickerPackRepository.deleteStickerFromPack(packIdentifier, stickerId)
                if (res is com.seventv.stickers.core.common.result.StickerResult.Success) {
                    deletedCount++
                }
            }
            _uiState.update {
                it.copy(
                    isDeletingInvalidStickers = false,
                    isDiagnosticDialogOpen = false,
                    userFeedbackMessage = UiText.StringResource(R.string.packs_clean_deleted_count, deletedCount)
                )
            }
            onSelectPackDetail(packIdentifier)
        }
    }

    // --- Single Pack Export ---
    fun onAddPackToWhatsApp(context: Context, pack: StickerPack) {
        val isInstalled = WhatsAppIntentHelper.isWhatsAppInstalled(context)
        if (!isInstalled) {
            _uiState.update { it.copy(exportEvent = WhatsAppExportEvent.WhatsAppNotInstalled) }
            return
        }

        if (pack.stickers.size < 3) {
            _uiState.update { it.copy(userFeedbackMessage = UiText.StringResource(R.string.packs_error_min_3)) }
            return
        }
        if (pack.stickers.size > 30) {
            _uiState.update { it.copy(userFeedbackMessage = UiText.StringResource(R.string.packs_error_max_30)) }
            return
        }

        val report = StickerPackInspector.inspect(pack)
        if (!report.isValid) {
            _uiState.update {
                it.copy(
                    packDiagnosticReport = report,
                    stickerIssues = report.issues.associateBy { issue -> issue.stickerId },
                    isDiagnosticDialogOpen = true
                )
            }
            return
        }

        _uiState.update { it.copy(exportEvent = WhatsAppExportEvent.LaunchIntent(pack)) }
    }

    fun syncWhitelist(context: Context, packIdentifier: String) {
        viewModelScope.launch {
            stickerPackRepository.syncWhitelistStatus(context, packIdentifier)
        }
    }

    fun markPackSynced(packIdentifier: String) {
        viewModelScope.launch {
            stickerPackRepository.markPackSynced(packIdentifier)
        }
    }

    // --- Single Pack Delete ---
    fun onOpenDeleteDialog(pack: StickerPack) {
        _uiState.update { it.copy(isDeleteConfirmDialogOpen = true, packToDelete = pack) }
    }

    fun onDismissDeleteDialog() {
        _uiState.update { it.copy(isDeleteConfirmDialogOpen = false, packToDelete = null) }
    }

    fun onConfirmDeletePack() {
        val pack = _uiState.value.packToDelete ?: return
        viewModelScope.launch {
            stickerPackRepository.deletePack(pack.identifier)
            _uiState.update {
                it.copy(
                    isDeleteConfirmDialogOpen = false,
                    packToDelete = null,
                    selectedPackDetail = if (it.selectedPackDetail?.identifier == pack.identifier) null else it.selectedPackDetail
                )
            }
        }
    }

    // --- Multi-Selection & Batch Actions ---
    fun onToggleSelectionMode() {
        _uiState.update {
            if (it.isSelectionMode) {
                it.copy(isSelectionMode = false, selectedPackIds = emptySet())
            } else {
                it.copy(isSelectionMode = true, selectedPackIds = emptySet())
            }
        }
    }

    fun onTogglePackSelection(packId: String) {
        _uiState.update { current ->
            val newSelection = if (packId in current.selectedPackIds) {
                current.selectedPackIds - packId
            } else {
                current.selectedPackIds + packId
            }
            current.copy(selectedPackIds = newSelection)
        }
    }

    fun onSelectAllPacks() {
        val packs = (_uiState.value.loadState as? PacksLoadState.Success)?.packs ?: return
        _uiState.update { it.copy(selectedPackIds = packs.map { pack -> pack.identifier }.toSet()) }
    }

    fun onClearSelection() {
        _uiState.update { it.copy(selectedPackIds = emptySet()) }
    }

    fun onOpenBulkDeleteDialog() {
        if (_uiState.value.selectedPackIds.isNotEmpty()) {
            _uiState.update { it.copy(isBulkDeleteConfirmDialogOpen = true) }
        }
    }

    fun onDismissBulkDeleteDialog() {
        _uiState.update { it.copy(isBulkDeleteConfirmDialogOpen = false) }
    }

    fun onConfirmBulkDelete() {
        val ids = _uiState.value.selectedPackIds.toList()
        if (ids.isEmpty()) {
            _uiState.update { it.copy(isBulkDeleteConfirmDialogOpen = false) }
            return
        }
        viewModelScope.launch {
            stickerPackRepository.deletePacks(ids)
            _uiState.update { current ->
                val detailRemoved = if (current.selectedPackDetail != null && current.selectedPackDetail.identifier in ids) null else current.selectedPackDetail
                current.copy(
                    isBulkDeleteConfirmDialogOpen = false,
                    isSelectionMode = false,
                    selectedPackIds = emptySet(),
                    selectedPackDetail = detailRemoved
                )
            }
        }
    }

    // --- Batch WhatsApp Add Chaining ---
    fun onStartBatchWhatsAppExport(context: Context) {
        val isInstalled = WhatsAppIntentHelper.isWhatsAppInstalled(context)
        if (!isInstalled) {
            _uiState.update { it.copy(exportEvent = WhatsAppExportEvent.WhatsAppNotInstalled) }
            return
        }

        val packs = (_uiState.value.loadState as? PacksLoadState.Success)?.packs ?: return
        val selectedPacks = packs.filter { it.identifier in _uiState.value.selectedPackIds }
        if (selectedPacks.isEmpty()) return

        val invalidPack = selectedPacks.find { it.stickers.size !in 3..30 }
        if (invalidPack != null) {
            _uiState.update {
                it.copy(
                    userFeedbackMessage = UiText.StringResource(
                        R.string.packs_error_invalid_count,
                        invalidPack.name,
                        invalidPack.stickers.size
                    )
                )
            }
            return
        }

        val firstPack = selectedPacks.first()
        val remainingQueue = selectedPacks.drop(1)
        _uiState.update {
            it.copy(
                exportQueue = remainingQueue,
                exportEvent = WhatsAppExportEvent.LaunchIntent(firstPack)
            )
        }
    }

    fun onAdvanceExportQueue(context: Context) {
        val currentQueue = _uiState.value.exportQueue
        if (currentQueue.isNotEmpty()) {
            val nextPack = currentQueue.first()
            val remaining = currentQueue.drop(1)
            _uiState.update {
                it.copy(
                    exportQueue = remaining,
                    exportEvent = WhatsAppExportEvent.LaunchIntent(nextPack)
                )
            }
        } else if (_uiState.value.isSelectionMode) {
            _uiState.update {
                it.copy(
                    isSelectionMode = false,
                    selectedPackIds = emptySet()
                )
            }
        }
    }

    fun onCancelExportQueue() {
        _uiState.update {
            it.copy(
                exportQueue = emptyList(),
                exportEvent = null
            )
        }
    }

    // --- Merge Packs ---
    fun onOpenMergeDialog() {
        val packs = (_uiState.value.loadState as? PacksLoadState.Success)?.packs ?: return
        val selectedPacks = packs.filter { it.identifier in _uiState.value.selectedPackIds }
        if (selectedPacks.size < 2) {
            _uiState.update { it.copy(userFeedbackMessage = UiText.StringResource(R.string.packs_error_merge_min)) }
            return
        }

        val isAnimated = selectedPacks.first().isAnimated
        if (selectedPacks.any { it.isAnimated != isAnimated }) {
            _uiState.update {
                it.copy(userFeedbackMessage = UiText.StringResource(R.string.packs_error_merge_mixed))
            }
            return
        }

        _uiState.update { it.copy(isMergeDialogOpen = true) }
    }

    fun onDismissMergeDialog() {
        _uiState.update { it.copy(isMergeDialogOpen = false) }
    }

    fun onConfirmMergePacks(baseName: String) {
        val trimmed = baseName.trim()
        if (trimmed.isBlank()) return
        val selectedIds = _uiState.value.selectedPackIds.toList()
        if (selectedIds.size < 2) return

        viewModelScope.launch {
            _uiState.update { it.copy(isMergingPacks = true) }
            val result = stickerPackRepository.mergePacks(selectedIds, trimmed)
            when (result) {
                is com.seventv.stickers.core.common.result.StickerResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isMergeDialogOpen = false,
                            isMergingPacks = false,
                            isSelectionMode = false,
                            selectedPackIds = emptySet(),
                            userFeedbackMessage = UiText.StringResource(
                                R.string.packs_merge_success,
                                result.data.size
                            )
                        )
                    }
                }
                is com.seventv.stickers.core.common.result.StickerResult.Failure -> {
                    val msg = when (result.error) {
                        is com.seventv.stickers.core.common.result.StickerError.UnsupportedFormat ->
                            UiText.StringResource(R.string.packs_error_merge_mixed)
                        is com.seventv.stickers.core.common.result.StickerError.InsufficientStickers ->
                            UiText.StringResource(R.string.packs_error_merge_total_min)
                        else -> UiText.StringResource(R.string.packs_error_merge_failed)
                    }
                    _uiState.update {
                        it.copy(
                            isMergingPacks = false,
                            userFeedbackMessage = msg
                        )
                    }
                }
            }
        }
    }

    // --- Rename Pack ---
    fun onOpenRenameDialog(pack: StickerPack) {
        _uiState.update { it.copy(isRenameDialogOpen = true, packToRename = pack) }
    }

    fun onDismissRenameDialog() {
        _uiState.update { it.copy(isRenameDialogOpen = false, packToRename = null) }
    }

    fun onConfirmRename(newName: String) {
        val pack = _uiState.value.packToRename ?: return
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            stickerPackRepository.renamePack(pack.identifier, trimmed)
            _uiState.update { current ->
                val updatedDetail = if (current.selectedPackDetail?.identifier == pack.identifier) {
                    current.selectedPackDetail.copy(name = trimmed)
                } else current.selectedPackDetail
                current.copy(
                    isRenameDialogOpen = false,
                    packToRename = null,
                    selectedPackDetail = updatedDetail
                )
            }
        }
    }

    // --- Duplicate Pack ---
    fun onOpenDuplicateDialog(pack: StickerPack) {
        _uiState.update { it.copy(isDuplicateDialogOpen = true, packToDuplicate = pack) }
    }

    fun onDismissDuplicateDialog() {
        _uiState.update { it.copy(isDuplicateDialogOpen = false, packToDuplicate = null) }
    }

    fun onConfirmDuplicatePack(newName: String) {
        val pack = _uiState.value.packToDuplicate ?: return
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        _uiState.update {
            it.copy(
                isDuplicateDialogOpen = false,
                packToDuplicate = null,
                userFeedbackMessage = UiText.StringResource(R.string.packs_duplicate_success, trimmed)
            )
        }
    }

    // --- Sticker Operations inside Detail ---
    fun onOpenDeleteStickerDialog(sticker: com.seventv.stickers.core.domain.model.PackSticker) {
        _uiState.update { it.copy(isDeleteStickerConfirmDialogOpen = true, stickerToDelete = sticker) }
    }

    fun onDismissDeleteStickerDialog() {
        _uiState.update { it.copy(isDeleteStickerConfirmDialogOpen = false, stickerToDelete = null) }
    }

    fun onConfirmDeleteSticker(packIdentifier: String) {
        val sticker = _uiState.value.stickerToDelete ?: return
        viewModelScope.launch {
            val result = stickerPackRepository.deleteStickerFromPack(packIdentifier, sticker.id)
            if (result is com.seventv.stickers.core.common.result.StickerResult.Success) {
                _uiState.update {
                    it.copy(
                        isDeleteStickerConfirmDialogOpen = false,
                        stickerToDelete = null,
                        userFeedbackMessage = UiText.StringResource(R.string.packs_sticker_deleted)
                    )
                }
                onSelectPackDetail(packIdentifier)
            } else {
                _uiState.update {
                    it.copy(
                        isDeleteStickerConfirmDialogOpen = false,
                        stickerToDelete = null,
                        userFeedbackMessage = UiText.StringResource(R.string.packs_error_delete_sticker)
                    )
                }
            }
        }
    }

    fun onUpdateStickerEmojis(packIdentifier: String, stickerId: String, emojis: List<String>) {
        viewModelScope.launch {
            val result = stickerPackRepository.updateStickerEmojis(stickerId, emojis)
            if (result is com.seventv.stickers.core.common.result.StickerResult.Success) {
                onSelectPackDetail(packIdentifier)
            }
        }
    }

    fun onToggleReorderMode() {
        _uiState.update { it.copy(isReorderMode = !it.isReorderMode) }
    }

    fun onSetReorderMode(enabled: Boolean) {
        _uiState.update { it.copy(isReorderMode = enabled) }
    }

    fun onDragStarted() {
        _uiState.update { it.copy(isDraggingSticker = true) }
    }

    fun onMoveSticker(packIdentifier: String, fromIndex: Int, toIndex: Int) {
        _uiState.update { current ->
            val detail = current.selectedPackDetail
            if (detail == null || detail.identifier != packIdentifier) return@update current
            val stickers = detail.stickers
            if (fromIndex !in stickers.indices || toIndex !in stickers.indices || fromIndex == toIndex) {
                return@update current
            }
            val mutable = stickers.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            val reindexed = mutable.mapIndexed { idx, sticker -> sticker.copy(sortOrder = idx) }
            val updatedDetail = detail.copy(stickers = reindexed)
            val updatedLoadState = (current.loadState as? PacksLoadState.Success)?.let { success ->
                PacksLoadState.Success(
                    success.packs.map { if (it.identifier == packIdentifier) updatedDetail else it }
                )
            } ?: current.loadState

            current.copy(
                loadState = updatedLoadState,
                selectedPackDetail = updatedDetail
            )
        }
    }

    fun onPersistStickerOrder(
        packIdentifier: String,
        orderedStickerIds: List<String>? = null
    ) {
        val detail = _uiState.value.selectedPackDetail
        val idsToPersist = orderedStickerIds ?: detail?.takeIf { it.identifier == packIdentifier }?.stickers?.map { it.id }
        _uiState.update { it.copy(isDraggingSticker = false) }
        if (idsToPersist.isNullOrEmpty()) return

        viewModelScope.launch {
            when (val result = stickerPackRepository.reorderStickers(packIdentifier, idsToPersist)) {
                is com.seventv.stickers.core.common.result.StickerResult.Success -> {
                    val refreshed = stickerPackRepository.getPack(packIdentifier)
                    if (refreshed is com.seventv.stickers.core.common.result.StickerResult.Success) {
                        val report = StickerPackInspector.inspect(refreshed.data)
                        _uiState.update {
                            it.copy(
                                selectedPackDetail = refreshed.data,
                                packDiagnosticReport = report,
                                stickerIssues = report.issues.associateBy { issue -> issue.stickerId }
                            )
                        }
                    }
                }
                is com.seventv.stickers.core.common.result.StickerResult.Failure -> {
                    val refreshed = stickerPackRepository.getPack(packIdentifier)
                    if (refreshed is com.seventv.stickers.core.common.result.StickerResult.Success) {
                        _uiState.update {
                            it.copy(
                                selectedPackDetail = refreshed.data,
                                userFeedbackMessage = UiText.StringResource(
                                    R.string.packs_error_reorder,
                                    result.error.toString()
                                )
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                userFeedbackMessage = UiText.StringResource(
                                    R.string.packs_error_reorder,
                                    result.error.toString()
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    fun onDragCancelled(packIdentifier: String) {
        _uiState.update { it.copy(isDraggingSticker = false) }
        viewModelScope.launch {
            val refreshed = stickerPackRepository.getPack(packIdentifier)
            if (refreshed is com.seventv.stickers.core.common.result.StickerResult.Success) {
                val report = StickerPackInspector.inspect(refreshed.data)
                _uiState.update {
                    it.copy(
                        selectedPackDetail = refreshed.data,
                        packDiagnosticReport = report,
                        stickerIssues = report.issues.associateBy { issue -> issue.stickerId }
                    )
                }
            }
        }
    }

    fun onRemoveStickerSound(packIdentifier: String, stickerId: String) {
        viewModelScope.launch {
            val res = stickerPackRepository.removeSoundFromSticker(packIdentifier, stickerId)
            if (res is com.seventv.stickers.core.common.result.StickerResult.Success) {
                val refreshed = stickerPackRepository.getPack(packIdentifier)
                if (refreshed is com.seventv.stickers.core.common.result.StickerResult.Success) {
                    val report = StickerPackInspector.inspect(refreshed.data)
                    _uiState.update {
                        it.copy(
                            selectedPackDetail = refreshed.data,
                            packDiagnosticReport = report,
                            stickerIssues = report.issues.associateBy { issue -> issue.stickerId },
                            userFeedbackMessage = UiText.StringResource(R.string.pack_detail_sound_removed)
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(userFeedbackMessage = UiText.StringResource(R.string.pack_detail_sound_removed))
                    }
                }
            }
        }
    }

    fun onSetStickerAsTrayIcon(packIdentifier: String, stickerId: String) {
        _uiState.update { current ->
            val detail = current.selectedPackDetail
            if (detail != null && detail.identifier == packIdentifier) {
                val target = detail.stickers.firstOrNull { it.id == stickerId }
                if (target != null) {
                    val reordered = (listOf(target) + detail.stickers.filter { it.id != stickerId })
                        .mapIndexed { idx, s -> s.copy(sortOrder = idx) }
                    val updatedDetail = detail.copy(stickers = reordered)
                    val updatedLoadState = (current.loadState as? PacksLoadState.Success)?.let { success ->
                        PacksLoadState.Success(
                            success.packs.map { if (it.identifier == packIdentifier) updatedDetail else it }
                        )
                    } ?: current.loadState
                    current.copy(
                        loadState = updatedLoadState,
                        selectedPackDetail = updatedDetail
                    )
                } else current
            } else current
        }

        viewModelScope.launch {
            when (val result = stickerPackRepository.setStickerAsTrayIcon(packIdentifier, stickerId)) {
                is com.seventv.stickers.core.common.result.StickerResult.Success -> {
                    val refreshed = stickerPackRepository.getPack(packIdentifier)
                    if (refreshed is com.seventv.stickers.core.common.result.StickerResult.Success) {
                        val report = StickerPackInspector.inspect(refreshed.data)
                        _uiState.update {
                            it.copy(
                                selectedPackDetail = refreshed.data,
                                packDiagnosticReport = report,
                                stickerIssues = report.issues.associateBy { issue -> issue.stickerId },
                                userFeedbackMessage = UiText.StringResource(R.string.packs_tray_updated)
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(userFeedbackMessage = UiText.StringResource(R.string.packs_tray_updated))
                        }
                    }
                }
                is com.seventv.stickers.core.common.result.StickerResult.Failure -> {
                    onSelectPackDetail(packIdentifier)
                    _uiState.update {
                        it.copy(
                            userFeedbackMessage = UiText.StringResource(
                                R.string.packs_error_tray_update,
                                result.error.toString()
                            )
                        )
                    }
                }
            }
        }
    }

    // --- Add Stickers Modal ---
    fun onOpenAddStickersDialog() {
        _uiState.update {
            it.copy(
                isAddStickersDialogOpen = true,
                searchQuery = "",
                searchResults = emptyList(),
                isSearching = false
            )
        }
    }

    fun onDismissAddStickersDialog() {
        _uiState.update {
            it.copy(
                isAddStickersDialogOpen = false,
                searchQuery = "",
                searchResults = emptyList(),
                isSearching = false
            )
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        if (query.isBlank()) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        val repo = sevenTvRepository ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true) }
            val result = repo.searchEmotes(query.trim())
            if (result is com.seventv.stickers.core.common.result.StickerResult.Success) {
                _uiState.update { it.copy(searchResults = result.data.distinctBy { e -> e.id }, isSearching = false) }
            } else {
                _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            }
        }
    }

    fun onAddEmoteToPack(packIdentifier: String, emote: com.seventv.stickers.core.network.model.SevenTvEmote) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAddingStickers = true) }
            val result = stickerPackRepository.addEmotesToPack(packIdentifier, listOf(emote))
            when (result) {
                is com.seventv.stickers.core.common.result.StickerResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isAddingStickers = false,
                            isAddStickersDialogOpen = false,
                            userFeedbackMessage = UiText.StringResource(
                                R.string.packs_sticker_added_to,
                                it.selectedPackDetail?.name ?: "Pack"
                            )
                        )
                    }
                    onSelectPackDetail(packIdentifier)
                }
                is com.seventv.stickers.core.common.result.StickerResult.Failure -> {
                    val msg = when (val error = result.error) {
                        is com.seventv.stickers.core.common.result.StickerError.ExceedsPackLimit ->
                            UiText.StringResource(R.string.packs_error_add_limit, error.max)
                        is com.seventv.stickers.core.common.result.StickerError.UnsupportedFormat ->
                            UiText.StringResource(R.string.packs_error_add_mixed)
                        else -> UiText.StringResource(R.string.packs_error_add_generic)
                    }
                    _uiState.update {
                        it.copy(
                            isAddingStickers = false,
                            userFeedbackMessage = msg
                        )
                    }
                }
            }
        }
    }

    fun onClearFeedbackMessage() {
        _uiState.update { it.copy(userFeedbackMessage = null) }
    }

    fun onClearExportEvent() {
        _uiState.update { it.copy(exportEvent = null) }
    }

    fun onCheckPackUpdates(pack: StickerPack) {
        val originSetId = pack.originSetId
        if (originSetId.isNullOrBlank()) {
            _uiState.update {
                it.copy(syncState = PackSyncState.Error(UiText.StringResource(R.string.packs_sync_not_linked)))
            }
            return
        }
        val availableSlots = 30 - pack.stickers.size
        if (availableSlots <= 0) {
            _uiState.update {
                it.copy(syncState = PackSyncState.Error(UiText.StringResource(R.string.packs_sync_pack_full)))
            }
            return
        }

        _uiState.update { it.copy(syncState = PackSyncState.Checking) }

        viewModelScope.launch {
            when (val result = stickerPackRepository.checkForPackUpdates(pack.identifier)) {
                is com.seventv.stickers.core.common.result.StickerResult.Success -> {
                    val newEmotes = result.data
                    if (newEmotes.isEmpty()) {
                        _uiState.update { it.copy(syncState = PackSyncState.UpToDate) }
                    } else {
                        val initialSelected = newEmotes.take(availableSlots).map { it.id }.toSet()
                        _uiState.update {
                            it.copy(
                                syncState = PackSyncState.NewEmotesAvailable(
                                    packIdentifier = pack.identifier,
                                    streamerName = pack.originStreamerName ?: pack.publisher,
                                    newEmotes = newEmotes,
                                    availableSlots = availableSlots
                                ),
                                selectedSyncEmoteIds = initialSelected
                            )
                        }
                    }
                }
                is com.seventv.stickers.core.common.result.StickerResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            syncState = PackSyncState.Error(
                                UiText.StringResource(R.string.packs_sync_check_error, result.error.toString())
                            )
                        )
                    }
                }
            }
        }
    }

    fun onToggleSyncEmoteSelection(emoteId: String, availableSlots: Int) {
        _uiState.update { state ->
            val current = state.selectedSyncEmoteIds.toMutableSet()
            if (current.contains(emoteId)) {
                current.remove(emoteId)
            } else {
                if (current.size < availableSlots) {
                    current.add(emoteId)
                }
            }
            state.copy(selectedSyncEmoteIds = current)
        }
    }

    fun onApplySyncUpdates() {
        val sync = _uiState.value.syncState as? PackSyncState.NewEmotesAvailable ?: return
        val selectedIds = _uiState.value.selectedSyncEmoteIds
        val emotesToAdd = sync.newEmotes.filter { selectedIds.contains(it.id) }
        if (emotesToAdd.isEmpty()) return

        _uiState.update { it.copy(isApplyingSync = true) }

        viewModelScope.launch {
            when (val result = stickerPackRepository.addEmotesToPack(sync.packIdentifier, emotesToAdd)) {
                is com.seventv.stickers.core.common.result.StickerResult.Success -> {
                    onSelectPackDetail(sync.packIdentifier)
                    _uiState.update {
                        it.copy(
                            syncState = PackSyncState.Idle,
                            selectedSyncEmoteIds = emptySet(),
                            isApplyingSync = false,
                            userFeedbackMessage = UiText.StringResource(
                                R.string.packs_sync_added_count,
                                emotesToAdd.size
                            )
                        )
                    }
                }
                is com.seventv.stickers.core.common.result.StickerResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isApplyingSync = false,
                            syncState = PackSyncState.Error(
                                UiText.StringResource(R.string.packs_sync_add_error, result.error.toString())
                            )
                        )
                    }
                }
            }
        }
    }

    fun onDismissSyncDialog() {
        _uiState.update {
            it.copy(
                syncState = PackSyncState.Idle,
                selectedSyncEmoteIds = emptySet()
            )
        }
    }

    class Factory(
        private val stickerPackRepository: StickerPackRepository,
        private val sevenTvRepository: com.seventv.stickers.data.repository.SevenTvRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PacksViewModel(stickerPackRepository, sevenTvRepository) as T
        }
    }
}
