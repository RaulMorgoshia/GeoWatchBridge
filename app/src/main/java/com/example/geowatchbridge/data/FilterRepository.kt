package com.example.geowatchbridge.data

import android.content.Context
import android.content.Intent
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "watch_filters")

data class InstalledAppItem(
    val packageName: String,
    val label: String
)

data class BridgeSettings(
    val stripNonAscii: Boolean = true,
    val uppercaseText: Boolean = false,
    val saveHistory: Boolean = true
)

class FilterRepository(private val context: Context) {

    private val enabledPackagesKey = stringSetPreferencesKey("enabled_packages")
    private val stripNonAsciiKey = booleanPreferencesKey("strip_non_ascii")
    private val uppercaseTextKey = booleanPreferencesKey("uppercase_text")
    private val saveHistoryKey = booleanPreferencesKey("save_history")

    val enabledPackagesFlow: Flow<Set<String>> =
        context.dataStore.data.map { prefs ->
            prefs[enabledPackagesKey] ?: emptySet()
        }

    val settingsFlow: Flow<BridgeSettings> =
        context.dataStore.data.map { prefs ->
            BridgeSettings(
                stripNonAscii = prefs[stripNonAsciiKey] ?: true,
                uppercaseText = prefs[uppercaseTextKey] ?: false,
                saveHistory = prefs[saveHistoryKey] ?: true
            )
        }

    suspend fun getSettings(): BridgeSettings = settingsFlow.first()

    suspend fun setStripNonAscii(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[stripNonAsciiKey] = enabled }
    }

    suspend fun setUppercaseText(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[uppercaseTextKey] = enabled }
    }

    suspend fun setSaveHistory(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[saveHistoryKey] = enabled }
    }

    suspend fun isPackageEnabled(packageName: String): Boolean {
        return enabledPackagesFlow.first().contains(packageName)
    }

    suspend fun setPackageEnabled(packageName: String, enabled: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[enabledPackagesKey]?.toMutableSet() ?: mutableSetOf()
            if (enabled) current.add(packageName) else current.remove(packageName)
            prefs[enabledPackagesKey] = current
        }
    }

    fun getLaunchableApps(): List<InstalledAppItem> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = pm.queryIntentActivities(intent, 0)

        val appsMap = mutableMapOf<String, InstalledAppItem>()
        for (resolveInfo in resolveInfos) {
            val packageName = resolveInfo.activityInfo.packageName
            if (packageName != context.packageName && !appsMap.containsKey(packageName)) {
                val label = resolveInfo.loadLabel(pm).toString()
                appsMap[packageName] = InstalledAppItem(packageName, label)
            }
        }
        return appsMap.values.sortedBy { it.label.lowercase() }
    }
}
