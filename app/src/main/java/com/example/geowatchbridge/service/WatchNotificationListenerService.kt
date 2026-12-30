package com.example.geowatchbridge.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.geowatchbridge.R
import com.example.geowatchbridge.data.FilterRepository
import com.example.geowatchbridge.data.NotificationHistoryItem
import com.example.geowatchbridge.data.NotificationHistoryRepository
import com.example.geowatchbridge.domain.GeorgianTransliterator
import com.example.geowatchbridge.domain.TransliterationOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WatchNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var filterRepository: FilterRepository
    private lateinit var historyRepository: NotificationHistoryRepository

    private var lastSignature: String? = null
    private var lastTimeMs: Long = 0L

    companion object {
        const val CHANNEL_ID = "geo_watch_relay"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Watch Transliterated Relay",
                    NotificationManager.IMPORTANCE_HIGH
                )
                manager.createNotificationChannel(channel)
            }
        }

        fun postRelayNotification(
            context: Context,
            sourcePkg: String,
            appLabel: String,
            title: String,
            text: String,
            fixedId: Int? = null
        ) {
            ensureChannel(context)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val header = if (title.isBlank()) "[$appLabel]" else "[$appLabel] $title"
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(context, CHANNEL_ID)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(context)
            }

            val notif = builder
                .setSmallIcon(R.drawable.ic_watch)
                .setContentTitle(header)
                .setContentText(text)
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .build()

            val id = fixedId ?: ((sourcePkg + "|" + title + "|" + System.currentTimeMillis()).hashCode() and 0x7FFFFFFF)
            manager.notify(id, notif)
        }
    }

    override fun onCreate() {
        super.onCreate()
        filterRepository = FilterRepository(applicationContext)
        historyRepository = NotificationHistoryRepository(applicationContext)
        ensureChannel(this)
    }

    @Suppress("DEPRECATION")
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg == packageName) return // loop-ის თავიდან აცილება

        val extras = sbn.notification.extras
        var title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()

        // Extract from MessagingStyle (WhatsApp, Messenger, Telegram)
        var text = ""
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        if (!messages.isNullOrEmpty()) {
            val latestMessage = messages.last()
            if (latestMessage is android.os.Bundle) {
                text = latestMessage.getCharSequence("text")?.toString().orEmpty()
                val sender = latestMessage.getCharSequence("sender")?.toString()
                if (!sender.isNullOrBlank()) {
                    if (title.isBlank()) {
                        title = sender
                    } else if (!title.contains(sender)) {
                        title = "$title ($sender)"
                    }
                }
            }
        }

        if (text.isBlank()) {
            text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
                ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
                ?: extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString()
                .orEmpty()
        }

        if (title.isBlank() && text.isBlank()) return

        serviceScope.launch {
            if (!filterRepository.isPackageEnabled(pkg)) return@launch

            val settings = filterRepository.getSettings()
            val options = TransliterationOptions(
                stripNonAscii = settings.stripNonAscii,
                uppercase = settings.uppercaseText
            )

            val latinTitle = GeorgianTransliterator.toLatin(title, options)
            val latinText = GeorgianTransliterator.toLatin(text, options)

            val now = System.currentTimeMillis()
            val sig = "$pkg|$latinTitle|$latinText"
            if (sig == lastSignature && now - lastTimeMs < 1500L) return@launch
            lastSignature = sig
            lastTimeMs = now

            val appLabel = runCatching {
                val info = packageManager.getApplicationInfo(pkg, 0)
                packageManager.getApplicationLabel(info).toString()
            }.getOrDefault(pkg)

            postRelayNotification(
                context = this@WatchNotificationListenerService,
                sourcePkg = pkg,
                appLabel = appLabel,
                title = latinTitle,
                text = latinText
            )

            if (settings.saveHistory) {
                historyRepository.add(
                    NotificationHistoryItem(
                        packageName = pkg,
                        appLabel = appLabel,
                        originalTitle = title,
                        originalText = text,
                        transliteratedTitle = latinTitle,
                        transliteratedText = latinText,
                        timestampMs = now,
                        wasRelayed = true
                    )
                )
            }
        }
    }
}
