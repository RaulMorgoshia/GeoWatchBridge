package com.example.geowatchbridge.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class NotificationHistoryItem(
    val id: String = UUID.randomUUID().toString(),
    val packageName: String,
    val appLabel: String,
    val originalTitle: String,
    val originalText: String,
    val transliteratedTitle: String,
    val transliteratedText: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val wasRelayed: Boolean = true
)

class NotificationHistoryRepository(context: Context) {

    private val historyFile = File(context.applicationContext.filesDir, FILE_NAME)

    val historyFlow: StateFlow<List<NotificationHistoryItem>> = sharedHistory.asStateFlow()

    suspend fun ensureLoaded() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!isLoaded) {
                sharedHistory.value = readFromDisk()
                isLoaded = true
            }
        }
    }

    suspend fun add(item: NotificationHistoryItem) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = if (isLoaded) sharedHistory.value else readFromDisk()
            val updated = (listOf(item) + current).take(MAX_ITEMS)
            writeToDisk(updated)
            sharedHistory.value = updated
            isLoaded = true
        }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = if (isLoaded) sharedHistory.value else readFromDisk()
            val updated = current.filterNot { it.id == id }
            writeToDisk(updated)
            sharedHistory.value = updated
            isLoaded = true
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        mutex.withLock {
            writeToDisk(emptyList())
            sharedHistory.value = emptyList()
            isLoaded = true
        }
    }

    private fun readFromDisk(): List<NotificationHistoryItem> {
        if (!historyFile.exists()) return emptyList()
        return runCatching {
            val raw = historyFile.readText(Charsets.UTF_8)
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        NotificationHistoryItem(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            packageName = obj.optString("packageName"),
                            appLabel = obj.optString("appLabel"),
                            originalTitle = obj.optString("originalTitle"),
                            originalText = obj.optString("originalText"),
                            transliteratedTitle = obj.optString("transliteratedTitle"),
                            transliteratedText = obj.optString("transliteratedText"),
                            timestampMs = obj.optLong("timestampMs", 0L),
                            wasRelayed = obj.optBoolean("wasRelayed", true)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeToDisk(items: List<NotificationHistoryItem>) {
        val array = JSONArray()
        for (item in items) {
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("packageName", item.packageName)
                    put("appLabel", item.appLabel)
                    put("originalTitle", item.originalTitle)
                    put("originalText", item.originalText)
                    put("transliteratedTitle", item.transliteratedTitle)
                    put("transliteratedText", item.transliteratedText)
                    put("timestampMs", item.timestampMs)
                    put("wasRelayed", item.wasRelayed)
                }
            )
        }
        val tmpFile = File(historyFile.parentFile, "$FILE_NAME.tmp")
        tmpFile.writeText(array.toString(), Charsets.UTF_8)
        tmpFile.renameTo(historyFile)
    }

    companion object {
        private const val FILE_NAME = "notification_history.json"
        private const val MAX_ITEMS = 300
        private val mutex = Mutex()
        private val sharedHistory = MutableStateFlow<List<NotificationHistoryItem>>(emptyList())
        @Volatile
        private var isLoaded = false
    }
}
