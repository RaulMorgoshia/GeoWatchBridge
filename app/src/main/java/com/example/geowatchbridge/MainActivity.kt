package com.example.geowatchbridge

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.geowatchbridge.data.BridgeSettings
import com.example.geowatchbridge.data.FilterRepository
import com.example.geowatchbridge.data.InstalledAppItem
import com.example.geowatchbridge.data.NotificationHistoryItem
import com.example.geowatchbridge.data.NotificationHistoryRepository
import com.example.geowatchbridge.domain.GeorgianTransliterator
import com.example.geowatchbridge.domain.TransliterationOptions
import com.example.geowatchbridge.service.WatchNotificationListenerService
import com.example.geowatchbridge.ui.AppFilterScreen
import com.example.geowatchbridge.ui.NotificationHistoryScreen
import com.example.geowatchbridge.ui.WatchSetupScreen
import com.example.geowatchbridge.watch.ImportedMiFitnessFile
import com.example.geowatchbridge.watch.MiFitnessBridge
import com.example.geowatchbridge.watch.MiFitnessFileImporter
import com.example.geowatchbridge.watch.MiFitnessStatus
import com.example.geowatchbridge.watch.WatchBleClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private var hasNotificationAccess by mutableStateOf(false)
    private var miFitnessStatus by mutableStateOf(
        MiFitnessStatus(isMiFitnessInstalled = false, miFitnessVersion = null, isWearableSdkPresent = false)
    )
    private var importedMiFitnessFile by mutableStateOf<ImportedMiFitnessFile?>(null)
    private var pendingBleMac: String? = null
    private lateinit var bleClient: WatchBleClient

    private val postNotifPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val bluetoothPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            val granted = results.values.all { it }
            val mac = pendingBleMac
            pendingBleMac = null
            if (granted && !mac.isNullOrBlank()) {
                bleClient.connect(mac)
            } else if (!granted) {
                Toast.makeText(
                    this,
                    "საჭიროა Bluetooth ნებართვა საათთან დასაკავშირებლად",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    private val miFitnessFilePickerLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            lifecycleScope.launch {
                MiFitnessFileImporter.importFromUri(this@MainActivity, uri)
                    .onSuccess { imported ->
                        importedMiFitnessFile = imported
                        Toast.makeText(
                            this@MainActivity,
                            "ფაილი შემოტანილია: ${imported.displayName}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(
                            this@MainActivity,
                            "შეცდომა: ${err.message ?: "ვერ შემოვიდა"}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bleClient = WatchBleClient(applicationContext)
        requestNotificationPermissionIfNeeded()
        hasNotificationAccess = isNotificationListenerEnabled()
        miFitnessStatus = MiFitnessBridge.checkStatus(this)
        importedMiFitnessFile = MiFitnessFileImporter.loadCurrent(this)
        refreshBleBondIfPermitted(importedMiFitnessFile?.detectedMac)
        refreshBleBondIfPermitted(importedMiFitnessFile?.detectedMac)

        val filterRepo = FilterRepository(applicationContext)
        val historyRepo = NotificationHistoryRepository(applicationContext)

        setContent {
            MaterialTheme {
                val scope = rememberCoroutineScope()
                val enabledPackages by filterRepo.enabledPackagesFlow.collectAsState(initial = emptySet())
                val settings by filterRepo.settingsFlow.collectAsState(initial = BridgeSettings())
                val history by historyRepo.historyFlow.collectAsState()
                val bleState by bleClient.state.collectAsState()
                var apps by remember { mutableStateOf(emptyList<InstalledAppItem>()) }
                var selectedTab by remember { mutableIntStateOf(0) }

                LaunchedEffect(Unit) {
                    historyRepo.ensureLoaded()
                    apps = withContext(Dispatchers.IO) { filterRepo.getLaunchableApps() }
                }

                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = { Text("ა") },
                                label = { Text("აპები") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (history.isNotEmpty()) {
                                                Badge {
                                                    val countText = if (history.size > 99) "99+" else history.size.toString()
                                                    Text(countText)
                                                }
                                            }
                                        }
                                    ) {
                                        Text("ი")
                                    }
                                },
                                label = { Text("ისტორია") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                icon = { Text("W") },
                                label = { Text("Watch S4") }
                            )
                        }
                    }
                ) { innerPadding ->
                    when (selectedTab) {
                        0 -> AppFilterScreen(
                            hasNotificationAccess = hasNotificationAccess,
                            onOpenNotificationSettings = {
                                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            },
                            settings = settings,
                            onToggleStripNonAscii = { enabled ->
                                scope.launch { filterRepo.setStripNonAscii(enabled) }
                            },
                            onToggleUppercase = { enabled ->
                                scope.launch { filterRepo.setUppercaseText(enabled) }
                            },
                            onToggleSaveHistory = { enabled ->
                                scope.launch { filterRepo.setSaveHistory(enabled) }
                            },
                            apps = apps,
                            enabledPackages = enabledPackages,
                            onToggleApp = { pkg, enabled ->
                                scope.launch { filterRepo.setPackageEnabled(pkg, enabled) }
                            },
                            onSendTestNotification = {
                                scope.launch {
                                    sendTestNotification(settings, historyRepo)
                                }
                            },
                            modifier = Modifier.padding(innerPadding)
                        )

                        1 -> NotificationHistoryScreen(
                            history = history,
                            onResendToWatch = { item ->
                                WatchNotificationListenerService.postRelayNotification(
                                    context = this@MainActivity,
                                    sourcePkg = item.packageName,
                                    appLabel = item.appLabel,
                                    title = item.transliteratedTitle,
                                    text = item.transliteratedText
                                )
                            },
                            onDeleteItem = { id ->
                                scope.launch { historyRepo.delete(id) }
                            },
                            onClearAll = {
                                scope.launch { historyRepo.clearAll() }
                            },
                            modifier = Modifier.padding(innerPadding)
                        )

                        2 -> WatchSetupScreen(
                            status = miFitnessStatus,
                            importedFile = importedMiFitnessFile,
                            bleState = bleState,
                            history = history,
                            onImportFileClick = {
                                miFitnessFilePickerLauncher.launch(arrayOf("*/*"))
                            },
                            onRemoveImportedFile = {
                                MiFitnessFileImporter.clear(this@MainActivity)
                                importedMiFitnessFile = null
                                Toast.makeText(
                                    this@MainActivity,
                                    "იმპორტირებული ფაილი წაიშალა",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onConnectBle = { mac ->
                                connectBleWithPermissions(mac)
                            },
                            onDisconnectBle = {
                                bleClient.disconnect()
                            },
                            onRefreshStatus = {
                                miFitnessStatus = MiFitnessBridge.checkStatus(this@MainActivity)
                                importedMiFitnessFile = MiFitnessFileImporter.loadCurrent(this@MainActivity)
                                refreshBleBondIfPermitted(importedMiFitnessFile?.detectedMac)
                            },
                            modifier = Modifier.padding(innerPadding)
                        )
                    }
                }
            }
        }
    }

    private fun refreshBleBondIfPermitted(mac: String?) {
        if (!::bleClient.isInitialized) return
        val hasPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        bleClient.refreshSystemBondInfo(mac, hasPerm)
    }

    private fun connectBleWithPermissions(mac: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val needed = arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            ).filter {
                ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
            }
            if (needed.isNotEmpty()) {
                pendingBleMac = mac
                bluetoothPermissionLauncher.launch(needed.toTypedArray())
                return
            }
        }
        bleClient.connect(mac)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::bleClient.isInitialized) {
            bleClient.disconnect()
        }
    }

    private suspend fun sendTestNotification(
        settings: BridgeSettings,
        historyRepo: NotificationHistoryRepository
    ) {
        val georgianTitle = "გიორგი"
        val georgianText = "გამარჯობა! როგორ ხარ? 😊"

        val options = TransliterationOptions(
            stripNonAscii = settings.stripNonAscii,
            uppercase = settings.uppercaseText
        )
        val latinTitle = GeorgianTransliterator.toLatin(georgianTitle, options)
        val latinText = GeorgianTransliterator.toLatin(georgianText, options)

        WatchNotificationListenerService.postRelayNotification(
            context = this,
            sourcePkg = "com.whatsapp",
            appLabel = "WhatsApp (Test)",
            title = latinTitle,
            text = latinText,
            fixedId = 9999
        )

        if (settings.saveHistory) {
            historyRepo.add(
                NotificationHistoryItem(
                    packageName = "com.whatsapp",
                    appLabel = "WhatsApp (Test)",
                    originalTitle = georgianTitle,
                    originalText = georgianText,
                    transliteratedTitle = latinTitle,
                    transliteratedText = latinText,
                    wasRelayed = true
                )
            )
        }
    }

    override fun onResume() {
        super.onResume()
        hasNotificationAccess = isNotificationListenerEnabled()
        miFitnessStatus = MiFitnessBridge.checkStatus(this)
        importedMiFitnessFile = MiFitnessFileImporter.loadCurrent(this)
        refreshBleBondIfPermitted(importedMiFitnessFile?.detectedMac)
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val enabledListeners = Settings.Secure.getString(
            contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val expected = ComponentName(this, WatchNotificationListenerService::class.java)
        return enabledListeners.split(':').any {
            ComponentName.unflattenFromString(it) == expected
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                postNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
