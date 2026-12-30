package com.example.geowatchbridge

import com.example.geowatchbridge.data.NotificationHistoryItem
import com.example.geowatchbridge.watch.WatchSyncProtocol
import org.junit.Assert.assertEquals
import org.junit.Test

class WatchSyncProtocolTest {

    @Test
    fun encodesSingleNotificationWithEscaping() {
        val item = NotificationHistoryItem(
            id = "id-1",
            packageName = "com.whatsapp",
            appLabel = "WhatsApp",
            originalTitle = "გიორგი",
            originalText = "გამარჯობა",
            transliteratedTitle = "Giorgi",
            transliteratedText = "line1\n\"quoted\"",
            timestampMs = 1700000000000L,
            wasRelayed = true
        )

        val expected =
            """{"type":"notif","item":{"id":"id-1","app":"WhatsApp","title":"Giorgi","text":"line1\n\"quoted\"","ts":1700000000000}}"""
        assertEquals(expected, WatchSyncProtocol.encodeNotification(item))
    }

    @Test
    fun encodesBatchAndClear() {
        val item = NotificationHistoryItem(
            id = "id-2",
            packageName = "org.telegram.messenger",
            appLabel = "Telegram",
            originalTitle = "ნინო",
            originalText = "როგორ ხარ?",
            transliteratedTitle = "Nino",
            transliteratedText = "rogor khar?",
            timestampMs = 1700000000001L
        )
        assertEquals(
            """{"type":"batch","items":[{"id":"id-2","app":"Telegram","title":"Nino","text":"rogor khar?","ts":1700000000001}]}""",
            WatchSyncProtocol.encodeBatch(listOf(item))
        )
        assertEquals("""{"type":"clear"}""", WatchSyncProtocol.encodeClear())
    }
}
