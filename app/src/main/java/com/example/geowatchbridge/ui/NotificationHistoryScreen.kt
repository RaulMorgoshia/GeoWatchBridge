package com.example.geowatchbridge.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.geowatchbridge.data.NotificationHistoryItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HistoryViewMode(val label: String) {
    BOTH("ორივე"),
    LATIN("საათი (Latin)"),
    ORIGINAL("ორიგინალი")
}

@Composable
fun NotificationHistoryScreen(
    history: List<NotificationHistoryItem>,
    onResendToWatch: (NotificationHistoryItem) -> Unit,
    onDeleteItem: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var viewMode by remember { mutableStateOf(HistoryViewMode.BOTH) }
    var showClearDialog by remember { mutableStateOf(false) }
    var selectedItem by remember { mutableStateOf<NotificationHistoryItem?>(null) }

    val timeFormatter = remember {
        SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
    }

    val filtered = remember(history, query) {
        if (query.isBlank()) history
        else history.filter { item ->
            item.appLabel.contains(query, ignoreCase = true) ||
                item.originalTitle.contains(query, ignoreCase = true) ||
                item.originalText.contains(query, ignoreCase = true) ||
                item.transliteratedTitle.contains(query, ignoreCase = true) ||
                item.transliteratedText.contains(query, ignoreCase = true)
        }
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
                text = "შეტყობინებების ისტორია",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (history.isNotEmpty()) {
                TextButton(onClick = { showClearDialog = true }) {
                    Text("გასუფთავება", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("ძებნა ისტორიაში") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HistoryViewMode.entries.forEach { mode ->
                FilterChip(
                    selected = viewMode == mode,
                    onClick = { viewMode = mode },
                    label = { Text(mode.label, maxLines = 1) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (history.isEmpty()) {
                            "ისტორია ცარიელია"
                        } else {
                            "ვერაფერი მოიძებნა"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (history.isEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "შემოსული და საათზე გაგზავნილი\nშეტყობინებები აქ შეინახება",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    HistoryCard(
                        item = item,
                        viewMode = viewMode,
                        formattedTime = timeFormatter.format(Date(item.timestampMs)),
                        onClick = { selectedItem = item },
                        onResend = { onResendToWatch(item) },
                        onDelete = { onDeleteItem(item.id) }
                    )
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("ისტორიის გასუფთავება") },
            text = { Text("ნამდვილად გსურთ ყველა ჩაწერილი შეტყობინების წაშლა?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearAll()
                        showClearDialog = false
                    }
                ) {
                    Text("წაშლა", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("გაუქმება")
                }
            }
        )
    }

    selectedItem?.let { item ->
        AlertDialog(
            onDismissRequest = { selectedItem = null },
            title = {
                Column {
                    Text(item.appLabel, style = MaterialTheme.typography.titleMedium)
                    Text(
                        timeFormatter.format(Date(item.timestampMs)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column {
                        Text(
                            "საათზე გაგზავნილი (Latin):",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (item.transliteratedTitle.isNotBlank()) {
                            Text(
                                item.transliteratedTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            item.transliteratedText,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    HorizontalDivider()
                    Column {
                        Text(
                            "ორიგინალი (ქართული):",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (item.originalTitle.isNotBlank()) {
                            Text(
                                item.originalTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            item.originalText,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResendToWatch(item)
                        selectedItem = null
                    }
                ) {
                    Text("თავიდან გაგზავნა")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedItem = null }) {
                    Text("დახურვა")
                }
            }
        )
    }
}

@Composable
private fun HistoryCard(
    item: NotificationHistoryItem,
    viewMode: HistoryViewMode,
    formattedTime: String,
    onClick: () -> Unit,
    onResend: () -> Unit,
    onDelete: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.appLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(6.dp))

            if (viewMode == HistoryViewMode.LATIN || viewMode == HistoryViewMode.BOTH) {
                if (item.transliteratedTitle.isNotBlank()) {
                    Text(
                        text = item.transliteratedTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = item.transliteratedText,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (viewMode == HistoryViewMode.BOTH) {
                Spacer(Modifier.height(6.dp))
                HorizontalDivider()
                Spacer(Modifier.height(4.dp))
            }

            if (viewMode == HistoryViewMode.ORIGINAL || viewMode == HistoryViewMode.BOTH) {
                val origLine = buildString {
                    if (item.originalTitle.isNotBlank()) {
                        append(item.originalTitle)
                        if (item.originalText.isNotBlank()) append(": ")
                    }
                    append(item.originalText)
                }
                Text(
                    text = origLine,
                    style = if (viewMode == HistoryViewMode.BOTH) {
                        MaterialTheme.typography.bodySmall
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    color = if (viewMode == HistoryViewMode.BOTH) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onResend, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                    Text("საათზე გაგზავნა", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(onClick = onDelete, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                    Text(
                        "წაშლა",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
