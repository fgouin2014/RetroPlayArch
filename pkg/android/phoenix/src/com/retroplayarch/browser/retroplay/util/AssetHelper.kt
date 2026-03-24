package com.retroplayarch.browser.retroplay.util

import android.content.Context
import java.io.File
import java.io.FileOutputStream

object AssetHelper {
    private const val LOGO_DIR = "logos"
    private const val PREF_NAME = "AssetSyncPrefs"
    private const val KEY_LAST_SYNC_VERSION = "last_logo_sync_version"

    /**
     * Synchronizes logo assets from assets/logosLightColor to internal data/logos directory.
     * Uses versionCode to avoid redundant copies.
     */
    fun syncLogoAssets(context: Context) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val currentVersion = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionCode
        } catch (e: Exception) {
            0
        }
        
        val lastSyncVersion = prefs.getInt(KEY_LAST_SYNC_VERSION, -1)

        // Only sync if version changed or never synced
        if (currentVersion != lastSyncVersion) {
            android.util.Log.i("AssetHelper", "Starting logo asset sync (v$currentVersion)")
            val success = performSync(context)
            if (success) {
                prefs.edit().putInt(KEY_LAST_SYNC_VERSION, currentVersion).apply()
                android.util.Log.i("AssetHelper", "Logo asset sync completed successfully")
            }
        }
    }

    private fun performSync(context: Context): Boolean {
        return try {
            val targetDir = File(context.filesDir, LOGO_DIR)
            if (!targetDir.exists()) targetDir.mkdirs()

            val assetManager = context.assets
            val files = assetManager.list("logosLightColor") ?: return false

            for (fileName in files) {
                if (fileName.endsWith(".png")) {
                    val targetFile = File(targetDir, fileName)
                    assetManager.open("logosLightColor/$fileName").use { input ->
                        FileOutputStream(targetFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }
            true
        } catch (e: Exception) {
            android.util.Log.e("AssetHelper", "Failed to sync logos", e)
            false
        }
    }

    /**
     * Synchronizes the kiosk configuration from assets.
     * Overwrites the internal file if the app version has changed.
     */
    fun syncKioskConfig(context: Context) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val packageInfo = try {
            context.packageManager.getPackageInfo(context.packageName, 0)
        } catch (e: Exception) {
            null
        }
        
        val lastUpdateTime = packageInfo?.lastUpdateTime ?: 0L
        val lastSyncTime = prefs.getLong("last_kiosk_sync_time", -1L)

        android.util.Log.d("AssetHelper", "Kiosk Sync Check: APK UpdateTime=$lastUpdateTime, LastSync=$lastSyncTime")

        // Sync if the app was reinstalled/updated (time changed)
        if (lastUpdateTime != lastSyncTime) {
            android.util.Log.i("AssetHelper", "Refreshing kiosk config from assets (Installation changed)")
            try {
                com.retroplayarch.browser.retroplay.ConfigFileHelper.ensureKioskSource(context, force = true)
                prefs.edit()
                    .putLong("last_kiosk_sync_time", lastUpdateTime)
                    .apply()
            } catch (e: Exception) {
                android.util.Log.e("AssetHelper", "Failed to sync kiosk config", e)
            }
        }
    }

    /**
     * Synchronizes all critical arcade overlays to internal storage.
     */
    fun syncOverlayAssets(context: Context) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val packageInfo = try {
            context.packageManager.getPackageInfo(context.packageName, 0)
        } catch (e: Exception) {
            null
        }
        
        val lastUpdateTime = packageInfo?.lastUpdateTime ?: 0L
        val lastOverlaySyncTime = prefs.getLong("last_overlay_sync_time", -1L)

        // Sync if the app was reinstalled/updated (time changed)
        if (lastUpdateTime != lastOverlaySyncTime) {
            android.util.Log.i("AssetHelper", "Refreshing arcade overlays from assets")
            try {
                com.retroplayarch.browser.retroplay.AssetsDownloader.ensureArcadeAutoOverlays(context)
                com.retroplayarch.browser.retroplay.AssetsDownloader.ensureArcadeCycler(context)
                com.retroplayarch.browser.retroplay.AssetsDownloader.ensureArcadeRetroPlayOverlays(context)
                
                prefs.edit()
                    .putLong("last_overlay_sync_time", lastUpdateTime)
                    .apply()
            } catch (e: Exception) {
                android.util.Log.e("AssetHelper", "Failed to sync arcade overlays", e)
            }
        }
    }

    /**
     * Gets the absolute path to the internal logos directory.
     */
    fun getInternalLogoDir(context: Context): String {
        return File(context.filesDir, LOGO_DIR).absolutePath
    }
}
