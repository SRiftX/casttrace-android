package com.streamcap.mobile.ui.rooms

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.streamcap.mobile.data.preferences.AppPreferences
import com.streamcap.mobile.data.repository.StreamCapRepository
import com.streamcap.mobile.domain.model.LiveRoomInfo
import com.streamcap.mobile.domain.model.LiveStatus
import com.streamcap.mobile.notification.LiveReminderNotifications
import com.streamcap.mobile.service.RecordingService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject

internal data class BrowserRoom(val info: LiveRoomInfo, val status: LiveStatus)
internal data class RecentRoom(val address: String, val name: String)

@HiltViewModel
internal class RoomBrowserViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: StreamCapRepository,
    private val preferences: AppPreferences,
) : ViewModel() {
    val rooms = repository.rooms
    val reminders = repository.reminders
    val settings = preferences.settings
    var lastPage: String? = null
    var desktop by mutableStateOf(true)
    var addedRoom by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var feedback by mutableStateOf<String?>(null)
        private set

    private val history = context.getSharedPreferences("room_browser", Context.MODE_PRIVATE)
    var recent by mutableStateOf(readHistory())
        private set

    private fun readHistory(): List<RecentRoom> = runCatching {
        val data = JSONArray(history.getString("recent_rooms", "[]"))
        buildList {
            for (index in 0 until minOf(20, data.length())) {
                val item = data.optJSONObject(index) ?: continue
                val url = item.optString("address").toHttpUrlOrNull() ?: continue
                val address = RoomBrowserLinks.historyAddress(url) ?: continue
                add(RecentRoom(address, item.getString("name")))
            }
        }
    }.getOrDefault(emptyList())

    private fun rememberRoom(info: LiveRoomInfo) {
        val url = info.normalizedUrl.toHttpUrlOrNull() ?: return
        val address = RoomBrowserLinks.historyAddress(url) ?: return
        val item = RecentRoom(address, info.anchorName.take(80))
        recent = (listOf(item) + recent.filterNot { it.address == address }).take(20)
        val data = JSONArray()
        recent.forEach { data.put(JSONObject().put("address", it.address).put("name", it.name)) }
        history.edit { putString("recent_rooms", data.toString()) }
    }

    fun clearHistory() {
        recent = emptyList()
        history.edit { remove("recent_rooms") }
    }

    suspend fun recognize(address: String): BrowserRoom? {
        delay(450)
        val result = try {
            withTimeoutOrNull(25_000) {
                withContext(Dispatchers.IO) { repository.inspectBrowserRoom(address) }
            }
        } catch (_: Exception) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            null
        } ?: return null
        val info = result.info ?: return null
        rememberRoom(info)
        return BrowserRoom(info, result.status)
    }

    fun save(info: LiveRoomInfo, reminder: Boolean) {
        if (saving) return
        saving = true
        viewModelScope.launch {
            try {
                if (reminder) {
                    val added = repository.addPreviewedReminder(info)
                    feedback = when {
                        !added -> "该主播已在提醒列表中"
                        !LiveReminderNotifications(context).canNotify -> "已添加提醒，请在系统设置中允许通知"
                        else -> "已添加提醒 · ${info.anchorName}"
                    }
                    if (added) {
                        runCatching { RecordingService.monitor(context) }
                            .onFailure { feedback = "提醒已保存，请到提醒页检查后台监控" }
                    }
                } else {
                    repository.addPreviewedRoom(info, preferences.settings.first().newRoomOptions())
                    addedRoom = true
                    feedback = "已添加 · ${info.anchorName}"
                }
            } catch (_: Exception) {
                ensureActive()
                feedback = "添加失败，请检查列表或稍后重试"
            } finally {
                saving = false
            }
        }
    }

    fun dismissFeedback() { feedback = null }
}
