package com.streamcap.mobile.ui.rooms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import com.streamcap.mobile.data.repository.StreamCapRepository
import com.streamcap.mobile.data.preferences.AppPreferences
import com.streamcap.mobile.data.preferences.UserSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.streamcap.mobile.domain.model.RoomRecordingOptions
import com.streamcap.mobile.domain.model.MAX_SEGMENT_SECONDS
import com.streamcap.mobile.domain.model.MIN_SEGMENT_SECONDS
import com.streamcap.mobile.data.preferences.RecordingTemplate
import com.streamcap.mobile.domain.model.LiveRoomInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal fun UserSettings.newRoomOptions() = RoomRecordingOptions(
    outputFormat = defaultFormat.takeIf { it in setOf("FLV", "TS", "MP4") } ?: "MP4",
    quality = defaultQuality,
    storageDirectoryUri = storageDirectoryUri,
    checkIntervalSeconds = checkIntervalSeconds,
    flvDirectDownload = true,
)

data class ImportLine(
    val original: String,
    val info: LiveRoomInfo? = null,
    val reason: String? = null,
) {
    val canImport: Boolean get() = info != null && reason == null
    val status: String get() = reason ?: "可添加"
}

data class BatchImportResult(val added: Int, val skipped: Int, val failed: List<ImportLine>)

data class AddRoomState(
    val url: String = "",
    val displayName: String = "",
    val mediaType: String = "视频",
    val outputFormat: String = "MP4",
    val quality: String = "原画",
    val flvDirectDownload: Boolean = true,
    val storageDirectoryUri: String? = null,
    val segmentEnabled: Boolean = true,
    val segmentMinutes: String = "30",
    val scheduledMonitoringEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val checkIntervalSeconds: String = "60",
    val isSaving: Boolean = false,
    val error: String? = null,
    val savedRoomId: Long? = null,
    val sharedText: String? = null,
    val preview: LiveRoomInfo? = null,
    val previewDuplicate: Boolean = false,
    val batchText: String = "",
    val batchPreview: List<ImportLine> = emptyList(),
    val batchProgress: String? = null,
    val batchError: String? = null,
    val batchResult: BatchImportResult? = null,
)

@HiltViewModel
class AddRoomViewModel @Inject constructor(
    private val repository: StreamCapRepository,
    private val preferences: AppPreferences,
) : ViewModel() {
    val templates = preferences.templates.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val _state = MutableStateFlow(AddRoomState())
    val state: StateFlow<AddRoomState> = _state

    init {
        viewModelScope.launch {
            val defaults = preferences.settings.first()
            _state.update {
                it.copy(
                    outputFormat = defaults.defaultFormat.takeIf { value -> value in setOf("FLV", "TS", "MP4") } ?: "MP4",
                    quality = defaults.defaultQuality,
                    storageDirectoryUri = defaults.storageDirectoryUri,
                    checkIntervalSeconds = defaults.checkIntervalSeconds.coerceIn(15, 3_600).toString(),
                )
            }
        }
    }

    fun setInitialUrl(url: String?) {
        if (!url.isNullOrBlank() && _state.value.url.isBlank()) {
            val extracted = RoomLinkInput.extract(url)
            _state.update { it.copy(url = extracted ?: url.trim(), sharedText = url.takeIf { extracted == null }) }
            if (extracted != null) preview()
        }
    }

    fun setUrl(value: String) = _state.update { it.copy(url = value, preview = null, previewDuplicate = false, error = null) }

    fun preview() {
        val input = RoomLinkInput.extract(_state.value.url) ?: _state.value.url.trim()
        if (input.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, error = null) }
            try {
                val (info, duplicate) = withContext(Dispatchers.IO) { repository.previewRoom(input) }
                _state.update { it.copy(url = info.normalizedUrl, preview = info, previewDuplicate = duplicate,
                    displayName = it.displayName.ifBlank { info.anchorName }, isSaving = false) }
            } catch (failure: Exception) {
                _state.update { it.copy(error = failure.message ?: "链接解析失败", isSaving = false) }
            }
        }
    }

    fun setBatchText(value: String) = _state.update {
        if (it.batchProgress != null) it
        else it.copy(batchText = value, batchPreview = emptyList(), batchResult = null, batchError = null)
    }

    fun previewBatch() {
        val snapshot = _state.value
        if (snapshot.batchProgress != null) return
        if (RoomLinkInput.exceedsLimit(snapshot.batchText)) {
            _state.update { it.copy(batchError = "一次最多导入 200 行，请拆分后重试") }
            return
        }
        val lines = RoomLinkInput.lines(snapshot.batchText)
        if (lines.isEmpty()) return
        _state.update { it.copy(batchProgress = "正在预览", batchPreview = emptyList(), batchResult = null, batchError = null) }
        viewModelScope.launch {
            val seen = mutableSetOf<String>()
            val resolved = mutableMapOf<String, Pair<LiveRoomInfo, Boolean>>()
            val result = withContext(Dispatchers.IO) {
                lines.mapIndexed { index, original ->
                    ensureActive()
                    _state.update { it.copy(batchProgress = "正在预览 ${index + 1}/${lines.size}") }
                    val url = RoomLinkInput.extract(original)
                    if (url == null) ImportLine(original, reason = "格式错误：没有链接")
                    else try {
                        val (info, duplicate) = resolved.getOrPut(url) { repository.previewRoom(url) }
                        val repeated = !seen.add(info.normalizedUrl)
                        ImportLine(original, info, when {
                            duplicate -> "已存在"
                            repeated -> "本次重复"
                            else -> null
                        })
                    } catch (failure: Exception) {
                        ensureActive()
                        ImportLine(original, reason = failure.message ?: "解析失败")
                    }
                }
            }
            _state.update { it.copy(batchProgress = null, batchPreview = result) }
        }
    }

    fun importBatch() {
        val snapshot = _state.value
        val candidates = snapshot.batchPreview.filter { it.canImport }
        if (candidates.isEmpty() || snapshot.batchProgress != null) return
        _state.update { it.copy(batchProgress = "正在添加", batchError = null) }
        viewModelScope.launch {
            val defaults = try {
                preferences.settings.first()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                _state.update { it.copy(batchProgress = null, batchError = "读取默认录制设置失败，请重试") }
                return@launch
            }
            val options = defaults.newRoomOptions()
            val failed = snapshot.batchPreview.filter { it.info == null }.toMutableList()
            val skipped = snapshot.batchPreview.size - candidates.size - failed.size
            var added = 0
            withContext(Dispatchers.IO) {
                candidates.forEachIndexed { index, line ->
                    ensureActive()
                    _state.update { it.copy(batchProgress = "正在添加 ${index + 1}/${candidates.size}") }
                    try {
                        repository.addPreviewedRoom(requireNotNull(line.info), options)
                        added++
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        failed += ImportLine(line.original, reason = failure.message ?: "添加失败")
                    }
                }
            }
            _state.update { it.copy(batchProgress = null, batchResult = BatchImportResult(added, skipped, failed), batchPreview = emptyList()) }
        }
    }

    fun setDisplayName(value: String) = _state.update { it.copy(displayName = value, error = null) }
    fun setMediaType(value: String) = _state.update { it.copy(mediaType = value) }
    fun setOutputFormat(value: String) = _state.update { it.copy(outputFormat = value) }
    fun setQuality(value: String) = _state.update { it.copy(quality = value) }
    fun setFlvDirectDownload(value: Boolean) = _state.update { it.copy(flvDirectDownload = value) }
    fun setStorageDirectoryUri(value: String?) = _state.update { it.copy(storageDirectoryUri = value) }
    fun setSegmentEnabled(value: Boolean) = _state.update { it.copy(segmentEnabled = value) }
    fun setSegmentMinutes(value: String) = _state.update { it.copy(segmentMinutes = value.filter(Char::isDigit).take(5)) }
    fun setScheduledMonitoringEnabled(value: Boolean) = _state.update { it.copy(scheduledMonitoringEnabled = value) }
    fun setNotificationsEnabled(value: Boolean) = _state.update { it.copy(notificationsEnabled = value) }
    fun setCheckIntervalSeconds(value: String) = _state.update {
        it.copy(checkIntervalSeconds = value.filter(Char::isDigit).take(4))
    }

    fun applyTemplate(template: RecordingTemplate) = _state.update {
        it.copy(outputFormat = template.format, quality = template.quality, segmentMinutes = (template.segmentSeconds / 60).toString(), checkIntervalSeconds = template.intervalSeconds.toString())
    }

    fun save() {
        val snapshot = _state.value
        if (snapshot.url.isBlank() || snapshot.isSaving) return
        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, error = null) }
            runCatching {
                repository.addRoom(
                    url = snapshot.url,
                    displayName = snapshot.displayName,
                    options = RoomRecordingOptions(
                        mediaType = snapshot.mediaType,
                        outputFormat = snapshot.outputFormat,
                        quality = snapshot.quality,
                        flvDirectDownload = snapshot.flvDirectDownload,
                        storageDirectoryUri = snapshot.storageDirectoryUri,
                        segmentEnabled = snapshot.segmentEnabled,
                        segmentSeconds = ((snapshot.segmentMinutes.toIntOrNull() ?: 30) * 60)
                            .coerceIn(MIN_SEGMENT_SECONDS, MAX_SEGMENT_SECONDS),
                        scheduledMonitoringEnabled = snapshot.scheduledMonitoringEnabled,
                        notificationsEnabled = snapshot.notificationsEnabled,
                        checkIntervalSeconds = snapshot.checkIntervalSeconds.toIntOrNull()?.coerceIn(15, 3_600) ?: 60,
                    ),
                )
            }.onSuccess { id ->
                _state.update { it.copy(isSaving = false, savedRoomId = id) }
            }.onFailure { error ->
                repository.log(
                    roomId = null,
                    sessionId = null,
                    level = "ERROR",
                    eventType = "ROOM_ADD_FAILED",
                    message = error.message ?: "无法添加直播间",
                )
                _state.update {
                    it.copy(isSaving = false, error = error.message ?: "无法添加这个直播间")
                }
            }
        }
    }
}
