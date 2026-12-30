package com.example.geowatchbridge.watch

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.zip.ZipFile

data class ExtractedWatchCredentials(
    val deviceName: String? = null,
    val model: String? = null,
    val mac: String? = null,
    val did: String? = null,
    val encryptKey: String? = null,
    val authKey: String? = null,
    val token: String? = null
) {
    val hasAnyKey: Boolean
        get() = !encryptKey.isNullOrBlank() || !authKey.isNullOrBlank()

    fun masked(value: String?): String? {
        if (value.isNullOrBlank()) return null
        return if (value.length <= 8) "••••"
        else "${value.take(4)}••••••${value.takeLast(4)}"
    }
}

data class ImportedMiFitnessFile(
    val displayName: String,
    val sizeBytes: Long,
    val importedAtMs: Long,
    val isZip: Boolean,
    val zipEntryCount: Int,
    val detectedMac: String?,
    val hasAuthKeyHint: Boolean,
    val summary: String,
    val credentials: ExtractedWatchCredentials = ExtractedWatchCredentials()
)

object MiFitnessFileImporter {

    private const val DIR_NAME = "mi_fitness_import"
    private const val DATA_FILE = "imported_file.bin"
    private const val META_NAME = "meta_name.txt"
    private const val MANUAL_MAC_FILE = "manual_mac.txt"

    private val macRegex = Regex("\\b([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}\\b")
    private val authKeyFieldRegex = Regex(""""authKey"\s*:\s*"([^"]+)"""")
    private val encryptKeyFieldRegex = Regex(""""encryptKey"\s*:\s*"([^"]+)"""")
    private val tokenFieldRegex = Regex(""""token"\s*:\s*"([^"]+)"""")
    private val macFieldRegex = Regex(""""mac"\s*:\s*"([0-9A-Fa-f:_-]{11,17})"""")
    private val nameFieldRegex = Regex(""""name"\s*:\s*"([^"]+)"""")
    private val modelFieldRegex = Regex(""""model"\s*:\s*"([^"]+)"""")
    private val didFieldRegex = Regex(""""did"\s*:\s*"([^"]+)"""")
    private val authKeyHintRegex = Regex("(auth[_-]?key|encryptKey|token|bindKey)", RegexOption.IGNORE_CASE)

    fun loadCurrent(context: Context): ImportedMiFitnessFile? {
        val dir = File(context.applicationContext.filesDir, DIR_NAME)
        val dataFile = File(dir, DATA_FILE)
        val nameFile = File(dir, META_NAME)
        val manualMacFile = File(dir, MANUAL_MAC_FILE)

        val manualMac = if (manualMacFile.exists()) {
            manualMacFile.readText(Charsets.UTF_8).trim().takeIf { it.isNotBlank() }
        } else {
            null
        }

        val hasData = dataFile.exists() && dataFile.length() > 0L
        if (!hasData && manualMac == null) return null

        val name = if (nameFile.exists()) {
            nameFile.readText(Charsets.UTF_8).trim().ifEmpty { DATA_FILE }
        } else {
            if (hasData) DATA_FILE else "ხელით მითითებული MAC"
        }

        val baseFile = if (hasData) {
            analyzeFile(
                file = dataFile,
                displayName = name,
                importedAtMs = dataFile.lastModified()
            )
        } else {
            ImportedMiFitnessFile(
                displayName = name,
                sizeBytes = 0L,
                importedAtMs = System.currentTimeMillis(),
                isZip = false,
                zipEntryCount = 0,
                detectedMac = manualMac,
                hasAuthKeyHint = false,
                summary = "ხელით მითითებული MAC მისამართი"
            )
        }

        val finalMac = manualMac ?: baseFile.detectedMac
        return baseFile.copy(
            detectedMac = finalMac,
            credentials = baseFile.credentials.copy(mac = finalMac)
        )
    }

    fun saveManualMac(context: Context, mac: String) {
        val dir = File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }
        File(dir, MANUAL_MAC_FILE).writeText(mac.trim(), Charsets.UTF_8)
    }

    suspend fun importFromUri(context: Context, uri: Uri): Result<ImportedMiFitnessFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appContext = context.applicationContext
                val displayName = resolveDisplayName(appContext, uri)
                val dir = File(appContext.filesDir, DIR_NAME).apply { mkdirs() }
                val target = File(dir, DATA_FILE)
                val tmp = File(dir, "$DATA_FILE.tmp")

                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { output ->
                        input.copyTo(output)
                    }
                } ?: error("ფაილის გახსნა ვერ მოხერხდა")

                if (tmp.length() == 0L) {
                    tmp.delete()
                    error("არჩეული ფაილი ცარიელია")
                }

                if (target.exists()) target.delete()
                tmp.renameTo(target)
                File(dir, META_NAME).writeText(displayName, Charsets.UTF_8)

                analyzeFile(
                    file = target,
                    displayName = displayName,
                    importedAtMs = target.lastModified()
                )
            }
        }

    fun clear(context: Context) {
        val dir = File(context.applicationContext.filesDir, DIR_NAME)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "mi_fitness_export"
    }

    private fun analyzeFile(
        file: File,
        displayName: String,
        importedAtMs: Long
    ): ImportedMiFitnessFile {
        val size = file.length()
        val isZip = runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(4)
                val read = input.read(header)
                read == 4 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()
            }
        }.getOrDefault(false)

        var zipEntryCount = 0
        var detectedMac: String? = null
        var hasAuthKeyHint = false
        var bestCreds = ExtractedWatchCredentials()

        val scanReader: (BufferedReader) -> Unit = { reader ->
            var curEncryptKey: String? = null
            var curAuthKey: String? = null
            var curToken: String? = null
            var curMac: String? = null
            var curName: String? = null
            var curModel: String? = null
            var curDid: String? = null
            var linesSinceKey = 999

            reader.forEachLine { line ->
                if (!hasAuthKeyHint && authKeyHintRegex.containsMatchIn(line)) {
                    hasAuthKeyHint = true
                }
                if (detectedMac == null) {
                    detectedMac = macRegex.find(line)?.value
                }

                // Track the JSON device block around encryptKey / authKey
                encryptKeyFieldRegex.find(line)?.groupValues?.getOrNull(1)?.let {
                    curEncryptKey = it
                    linesSinceKey = 0
                }
                authKeyFieldRegex.find(line)?.groupValues?.getOrNull(1)?.let {
                    curAuthKey = it
                    linesSinceKey = 0
                }

                if (linesSinceKey <= 15) {
                    tokenFieldRegex.find(line)?.groupValues?.getOrNull(1)?.let { curToken = it }
                    macFieldRegex.find(line)?.groupValues?.getOrNull(1)?.let { curMac = it }
                    nameFieldRegex.find(line)?.groupValues?.getOrNull(1)?.let { curName = it.trim() }
                    modelFieldRegex.find(line)?.groupValues?.getOrNull(1)?.let { curModel = it.trim() }
                    didFieldRegex.find(line)?.groupValues?.getOrNull(1)?.let { curDid = it.trim() }

                    val hasKey = !curEncryptKey.isNullOrBlank() || !curAuthKey.isNullOrBlank()
                    val isWatch = curName?.contains("watch", ignoreCase = true) == true ||
                        curModel?.contains("watch", ignoreCase = true) == true
                    if (hasKey && (!bestCreds.hasAnyKey || (isWatch && bestCreds.deviceName == null) ||
                            (curName != null && curMac != null && curModel != null))
                    ) {
                        bestCreds = ExtractedWatchCredentials(
                            deviceName = curName ?: bestCreds.deviceName,
                            model = curModel ?: bestCreds.model,
                            mac = curMac ?: bestCreds.mac,
                            did = curDid ?: bestCreds.did,
                            encryptKey = curEncryptKey ?: bestCreds.encryptKey,
                            authKey = curAuthKey ?: bestCreds.authKey,
                            token = curToken ?: bestCreds.token
                        )
                    }
                    linesSinceKey++
                }
            }
        }

        val summary: String
        if (isZip) {
            runCatching {
                ZipFile(file).use { zip ->
                    val entries = zip.entries().toList().filterNot { it.isDirectory }
                    zipEntryCount = entries.size
                    // Prioritize main logs where device JSON blocks live
                    val ordered = entries.sortedBy { entry ->
                        when {
                            entry.name.contains("main.log", ignoreCase = true) -> 0
                            entry.name.contains("device.log", ignoreCase = true) -> 1
                            else -> 2
                        }
                    }
                    for (entry in ordered) {
                        runCatching {
                            zip.getInputStream(entry).use { stream ->
                                BufferedReader(InputStreamReader(stream, Charsets.UTF_8), 64 * 1024).use(scanReader)
                            }
                        }
                    }
                }
            }
            summary = "ZIP არქივი ($zipEntryCount ფაილი)"
        } else {
            runCatching {
                file.inputStream().use { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8), 64 * 1024).use(scanReader)
                }
            }
            summary = if (displayName.endsWith(".json", ignoreCase = true)) {
                "JSON ფაილი"
            } else {
                "ტექსტური/ლოგ ფაილი"
            }
        }

        return ImportedMiFitnessFile(
            displayName = displayName,
            sizeBytes = size,
            importedAtMs = importedAtMs,
            isZip = isZip,
            zipEntryCount = zipEntryCount,
            detectedMac = bestCreds.mac ?: detectedMac,
            hasAuthKeyHint = hasAuthKeyHint || bestCreds.hasAnyKey,
            summary = summary,
            credentials = bestCreds
        )
    }
}
