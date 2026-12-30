package com.example.geowatchbridge.watch

import android.content.Context
import android.content.Intent

data class MiFitnessStatus(
    val isMiFitnessInstalled: Boolean,
    val miFitnessVersion: String?,
    val isWearableSdkPresent: Boolean,
    val watchAppPackage: String = WatchSyncProtocol.WATCH_APP_PACKAGE
)

object MiFitnessBridge {

    const val MI_FITNESS_PACKAGE = "com.xiaomi.wearable"

    fun checkStatus(context: Context): MiFitnessStatus {
        val version = runCatching {
            val info = context.packageManager.getPackageInfo(MI_FITNESS_PACKAGE, 0)
            info.versionName ?: "unknown"
        }.getOrNull()

        val sdkPresent = runCatching {
            Class.forName("com.xiaomi.xms.wearable.Wearable")
            true
        }.getOrDefault(false)

        return MiFitnessStatus(
            isMiFitnessInstalled = version != null,
            miFitnessVersion = version,
            isWearableSdkPresent = sdkPresent
        )
    }

    fun openMiFitness(context: Context): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(MI_FITNESS_PACKAGE)
            ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    @Suppress("UNUSED_PARAMETER")
    fun openMiFitnessAppInfo(context: Context): Boolean {
        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = android.net.Uri.parse("package:$MI_FITNESS_PACKAGE")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
