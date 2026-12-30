package com.example.geowatchbridge.watch

import com.example.geowatchbridge.data.NotificationHistoryItem

/**
 * JSON protocol shared with the Xiaomi Watch S4 QuickApp (`watch-app/src/app.ux`).
 *
 * Package ID on the watch: [WATCH_APP_PACKAGE]
 *
 * Send these UTF-8 JSON payloads over Xiaomi Wearable SDK (`MessageApi.sendMessage`)
 * once the official `com.xiaomi.xms.wearable` AAR is added to `app/libs/`.
 */
object WatchSyncProtocol {

    const val WATCH_APP_PACKAGE = "com.example.geowatchbridge.watch"
    const val MAX_BATCH_SIZE = 100

    fun encodeNotification(item: NotificationHistoryItem): String {
        return """{"type":"notif","item":${encodeItem(item)}}"""
    }

    fun encodeBatch(items: List<NotificationHistoryItem>): String {
        val capped = items.take(MAX_BATCH_SIZE)
        val joined = capped.joinToString(",") { encodeItem(it) }
        return """{"type":"batch","items":[$joined]}"""
    }

    fun encodeClear(): String = """{"type":"clear"}"""

    private fun encodeItem(item: NotificationHistoryItem): String {
        val app = escapeJson(item.appLabel)
        val title = escapeJson(item.transliteratedTitle)
        val text = escapeJson(item.transliteratedText)
        val id = escapeJson(item.id)
        return """{"id":"$id","app":"$app","title":"$title","text":"$text","ts":${item.timestampMs}}"""
    }

    internal fun escapeJson(value: String): String {
        val sb = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append("\\u%04x".format(ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        return sb.toString()
    }
}
