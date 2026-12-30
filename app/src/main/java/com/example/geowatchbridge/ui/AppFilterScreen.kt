package com.example.geowatchbridge.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.geowatchbridge.data.BridgeSettings
import com.example.geowatchbridge.data.InstalledAppItem
import com.example.geowatchbridge.domain.GeorgianTransliterator
import com.example.geowatchbridge.domain.TransliterationOptions

@Composable
fun AppFilterScreen(
    hasNotificationAccess: Boolean,
    onOpenNotificationSettings: () -> Unit,
    settings: BridgeSettings,
    onToggleStripNonAscii: (Boolean) -> Unit,
    onToggleUppercase: (Boolean) -> Unit,
    onToggleSaveHistory: (Boolean) -> Unit,
    apps: List<InstalledAppItem>,
    enabledPackages: Set<String>,
    onToggleApp: (String, Boolean) -> Unit,
    onSendTestNotification: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }

    val filtered = remember(apps, query) {
        if (query.isBlank()) apps
        else apps.filter {
            it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }

    val previewSample = "გიორგი: გამარჯობა! როგორ ხარ? 😊"
    val previewOutput = remember(settings.stripNonAscii, settings.uppercaseText) {
        GeorgianTransliterator.toLatin(
            previewSample,
            TransliterationOptions(
                stripNonAscii = settings.stripNonAscii,
                uppercase = settings.uppercaseText
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "GeoWatchBridge",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            TextButton(onClick = { showSettings = !showSettings }) {
                Text(if (showSettings) "დამალვა" else "პარამეტრები")
            }
        }

        if (!hasNotificationAccess) {
            Spacer(Modifier.height(8.dp))
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        "საჭიროა Notification Access ნებართვა",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onOpenNotificationSettings) {
                        Text("პარამეტრების გახსნა")
                    }
                }
            }
        }

        if (showSettings) {
            Spacer(Modifier.height(8.dp))
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        text = "ტრანსლიტერაციის პარამეტრები",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "მაგ: $previewOutput",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(8.dp))

                    SettingSwitchRow(
                        title = "მხოლოდ ლათინური / ASCII",
                        subtitle = "ემოჯების და უცხო სიმბოლოების წაშლა (კუბიკების გარეშე)",
                        checked = settings.stripNonAscii,
                        onCheckedChange = onToggleStripNonAscii
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    SettingSwitchRow(
                        title = "დიდი ასოები (UPPERCASE)",
                        subtitle = "საათზე უკეთესი წაკითხვისთვის",
                        checked = settings.uppercaseText,
                        onCheckedChange = onToggleUppercase
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    SettingSwitchRow(
                        title = "ისტორიის შენახვა",
                        subtitle = "გადმოცემული შეტყობინებების ჩაწერა ისტორიაში",
                        checked = settings.saveHistory,
                        onCheckedChange = onToggleSaveHistory
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("აპლიკაციის ძებნა") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))

        Button(
            onClick = onSendTestNotification,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("სატესტო მესიჯის გაგზავნა")
        }
        Spacer(Modifier.height(8.dp))

        Text(
            text = "ჩართულია: ${enabledPackages.size} აპი",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(filtered, key = { it.packageName }) { app ->
                val checked = enabledPackages.contains(app.packageName)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(app.label, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            app.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = checked,
                        onCheckedChange = { onToggleApp(app.packageName, it) }
                    )
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
