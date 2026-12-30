package com.example.geowatchbridge.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.geowatchbridge.data.NotificationHistoryItem
import com.example.geowatchbridge.watch.BleConnectionStatus
import com.example.geowatchbridge.watch.ImportedMiFitnessFile
import com.example.geowatchbridge.watch.MiFitnessFileImporter
import com.example.geowatchbridge.watch.MiFitnessBridge
import com.example.geowatchbridge.watch.MiFitnessStatus
import com.example.geowatchbridge.watch.WatchBleState
import com.example.geowatchbridge.watch.WatchSyncProtocol
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WatchSetupScreen(
    status: MiFitnessStatus,
    importedFile: ImportedMiFitnessFile?,
    bleState: WatchBleState,
    history: List<NotificationHistoryItem>,
    onImportFileClick: () -> Unit,
    onRemoveImportedFile: () -> Unit,
    onConnectBle: (String) -> Unit,
    onDisconnectBle: () -> Unit,
    onRefreshStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Xiaomi Watch S4",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold
        )

        // 1. Direct BLE connection card
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            val targetMac = importedFile?.detectedMac
            val isConnectedOrBusy = bleState.status == BleConnectionStatus.CONNECTED ||
                bleState.status == BleConnectionStatus.CONNECTING ||
                bleState.status == BleConnectionStatus.DISCOVERING

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Bluetooth / GATT კავშირი (საათთან)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                StatusRow(
                    label = "სისტემური Bluetooth",
                    value = when {
                        !bleState.hasBluetoothPermission -> "საჭიროა ნებართვა"
                        bleState.isSystemBonded -> "დაწყვილებულია${bleState.bondedName?.let { " ($it)" } ?: ""}"
                        else -> "ვერ მოიძებნა"
                    },
                    isOk = bleState.hasBluetoothPermission && bleState.isSystemBonded
                )
                StatusRow(
                    label = "GeoWatch GATT არხი",
                    value = bleState.status.labelKa,
                    isOk = bleState.status == BleConnectionStatus.CONNECTED ||
                        bleState.status == BleConnectionStatus.CONNECTING ||
                        bleState.status == BleConnectionStatus.DISCOVERING
                )
                if (bleState.classicUuids.isNotEmpty()) {
                    Text(
                        text = "SDP / RFCOMM UUID-ები (${bleState.classicUuids.size}):\n" +
                            bleState.classicUuids.joinToString("\n") { " • $it" },
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (bleState.mtu != null) {
                    StatusRow("MTU", "${bleState.mtu} bytes", true)
                }
                if (!bleState.errorMessage.isNullOrBlank()) {
                    Text(
                        text = bleState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Text(
                    text = "💡 შენიშვნა: საათს ერთდროულად მხოლოდ ერთი აქტიური GATT კავშირი შეიძლება ჰქონდეს. თუ კავშირი იჭედება (მაგ. Status 133), აუცილებლად დახურეთ/ჩამოხსენით ოფიციალური Mi Fitness აპი ფონური რეჟიმიდან!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isConnectedOrBusy) {
                        OutlinedButton(
                            onClick = onDisconnectBle,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("გათიშვა", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        Button(
                            onClick = {
                                if (!targetMac.isNullOrBlank()) {
                                    onConnectBle(targetMac)
                                } else {
                                    Toast.makeText(
                                        context,
                                        "ჯერ შემოიტანე Mi Fitness log.zip (MAC-ით)",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            enabled = !targetMac.isNullOrBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("BLE დაკავშირება")
                        }
                    }
                }

                if (bleState.services.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "აღმოჩენილი GATT სერვისები (${bleState.services.size}):",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    bleState.services.forEach { svc ->
                        Column(modifier = Modifier.padding(vertical = 2.dp)) {
                            Text(
                                text = (if (svc.isKnownXiaomi) "★ " else "") + svc.uuid,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = if (svc.isKnownXiaomi) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            svc.characteristics.forEach { ch ->
                                Text(
                                    text = "   • ${ch.uuid} [${ch.propertiesLabel}]",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val report = buildString {
                                appendLine("Watch S4 GATT (${bleState.targetMac}, MTU=${bleState.mtu})")
                                bleState.services.forEach { svc ->
                                    appendLine("SVC ${svc.uuid}")
                                    svc.characteristics.forEach { ch ->
                                        appendLine("  CHR ${ch.uuid} [${ch.propertiesLabel}]")
                                    }
                                }
                            }
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("Watch S4 GATT", report))
                            Toast.makeText(context, "GATT UUID-ები დაკოპირდა", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("GATT UUID-ების კოპირება")
                    }
                }

                if (bleState.logs.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = bleState.logs.takeLast(5).joinToString("\n"),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 2. Mi Fitness exported file import card
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Mi Fitness-ის ფაილის იმპორტი",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Mi Fitness-ში ლოგოზე 10-ჯერ დაჭერის შემდეგ შენახული ფაილი (log.zip) აირჩიე აქ.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (importedFile != null) {
                    val dateStr = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
                        .format(Date(importedFile.importedAtMs))
                    val sizeKb = "%.1f KB".format(importedFile.sizeBytes / 1024.0)
                    val creds = importedFile.credentials

                    HorizontalDivider()
                    StatusRow("ფაილი", importedFile.displayName, true)
                    StatusRow("ტიპი / ზომა", "${importedFile.summary} • $sizeKb", true)
                    StatusRow("დამატებულია", dateStr, true)

                    if (!creds.deviceName.isNullOrBlank()) {
                        StatusRow("მოწყობილობა", creds.deviceName, true)
                    }
                    if (!creds.model.isNullOrBlank()) {
                        StatusRow("მოდელი", creds.model, true)
                    }
                    if (!importedFile.detectedMac.isNullOrBlank()) {
                        StatusRow("MAC მისამართი", importedFile.detectedMac, true)
                    }
                    if (!creds.did.isNullOrBlank()) {
                        StatusRow("Device ID (did)", creds.masked(creds.did) ?: "—", true)
                    }
                    StatusRow(
                        label = "encryptKey",
                        value = creds.masked(creds.encryptKey) ?: "ვერ მოიძებნა",
                        isOk = !creds.encryptKey.isNullOrBlank()
                    )
                    if (!creds.authKey.isNullOrBlank()) {
                        StatusRow(
                            label = "authKey",
                            value = creds.masked(creds.authKey) ?: "—",
                            isOk = true
                        )
                    }
                    StatusRow(
                        label = "token",
                        value = if (!creds.token.isNullOrBlank()) "ნაპოვნია" else "ვერ მოიძებნა",
                        isOk = !creds.token.isNullOrBlank()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onImportFileClick,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("ფაილის შეცვლა")
                        }
                        OutlinedButton(onClick = onRemoveImportedFile) {
                            Text("წაშლა", color = MaterialTheme.colorScheme.error)
                        }
                    }
                } else {
                    Button(
                        onClick = onImportFileClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("ფაილის არჩევა სტორიჯიდან")
                    }
                }

                Spacer(Modifier.height(4.dp))
                var macInput by remember(importedFile?.detectedMac) {
                    mutableStateOf(importedFile?.detectedMac ?: "")
                }
                OutlinedTextField(
                    value = macInput,
                    onValueChange = { macInput = it },
                    label = { Text("საათის MAC მისამართი (მაგ: AA:BB:CC:DD:EE:FF)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (macInput.isNotBlank()) {
                            MiFitnessFileImporter.saveManualMac(context, macInput)
                            onRefreshStatus()
                            Toast.makeText(context, "MAC მისამართი შენახულია", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = macInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("MAC მისამართის შენახვა / გამოყენება")
                }

                if (bleState.bondedDevices.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "დაწყვილებული Bluetooth მოწყობილობები:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    bleState.bondedDevices.forEach { dev ->
                        OutlinedButton(
                            onClick = {
                                MiFitnessFileImporter.saveManualMac(context, dev.address)
                                macInput = dev.address
                                onRefreshStatus()
                                Toast.makeText(context, "არჩეულია: ${dev.name}", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("⌚ ${dev.name} (${dev.address})")
                        }
                    }
                }
            }
        }

        // 3. Connection status card
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "კავშირის სტატუსი",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                StatusRow(
                    label = "Mi Fitness",
                    value = if (status.isMiFitnessInstalled) {
                        "დაინსტალირებულია (v${status.miFitnessVersion})"
                    } else {
                        "ვერ მოიძებნა"
                    },
                    isOk = status.isMiFitnessInstalled
                )
                StatusRow(
                    label = "საათის აპის ID",
                    value = status.watchAppPackage,
                    isOk = true
                )
                StatusRow(
                    label = "გასაგზავნი შეტყობინებები",
                    value = "${history.size} ჩანაწერი",
                    isOk = true
                )

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val opened = MiFitnessBridge.openMiFitness(context)
                            if (!opened) {
                                Toast.makeText(
                                    context,
                                    "Mi Fitness არ არის დაინსტალირებული",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        enabled = status.isMiFitnessInstalled,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Mi Fitness-ის გახსნა")
                    }
                    OutlinedButton(onClick = onRefreshStatus) {
                        Text("განახლება")
                    }
                }
            }
        }

        // 4. Test JSON export
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "სატესტო JSON პაკეტი",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedButton(
                    onClick = {
                        val json = WatchSyncProtocol.encodeBatch(history)
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("GeoWatch Sync JSON", json))
                        Toast.makeText(
                            context,
                            "JSON დაკოპირდა (${history.size} შეტყობინება)",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("ისტორიის JSON-ის კოპირება")
                }
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String, isOk: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = if (isOk) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.error
            }
        )
    }
}
