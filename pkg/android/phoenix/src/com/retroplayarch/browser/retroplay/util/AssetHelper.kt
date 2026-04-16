package com.retroplayarch.browser.retroplay.util

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object AssetHelper {
    private const val LOGO_DIR = "logos"
    private const val PREF_NAME = "AssetSyncPrefs"
    private const val KEY_LAST_SYNC_VERSION = "last_logo_sync_version"
    
    // PHOENIX: Process-level guards to prevent redundant syncs during relaunches
    @Volatile private var isLogoSynced = false
    @Volatile private var isKioskSynced = false
    @Volatile private var isOverlaySynced = false

    /**
     * Synchronizes logo assets from assets/logos to internal data/logos directory.
     * Uses versionCode to avoid redundant copies.
     */
    fun syncLogoAssets(context: Context) {
        if (isLogoSynced) return
        
        // PHOENIX: Absolute Background Sync. 
        // We do NOT block the UI thread and we wait for the UI to settle (3s)
        // to avoid AssetManager lock contention (Davey! mitigation).
        CoroutineScope(Dispatchers.IO).launch {
            delay(3000)
            
            val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val packageInfo = try {
                context.packageManager.getPackageInfo(context.packageName, 0)
            } catch (e: Exception) {
                null
            }
            val currentVersion = packageInfo?.let { 
                androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(it).toInt() 
            } ?: 0
            
            val lastSyncVersion = prefs.getInt(KEY_LAST_SYNC_VERSION, -1)

            if (currentVersion != lastSyncVersion) {
                android.util.Log.i("AssetHelper", "Delayed background sync started (v$currentVersion)")
                val success = performSync(context)
                if (success) {
                    prefs.edit().putInt(KEY_LAST_SYNC_VERSION, currentVersion).apply()
                    android.util.Log.i("AssetHelper", "Delayed background sync completed.")
                }
            }
        }
        isLogoSynced = true
    }

    private fun performSync(context: Context): Boolean {
        return try {
            val targetDir = File(context.filesDir, LOGO_DIR)
            if (!targetDir.exists()) targetDir.mkdirs()

            syncAssetsRecursively(context, "logos", targetDir)
            true
        } catch (e: Exception) {
            android.util.Log.e("AssetHelper", "Failed to sync logos", e)
            false
        }
    }

    private fun syncAssetsRecursively(context: Context, assetPath: String, targetDir: File) {
        val assetManager = context.assets
        val list = assetManager.list(assetPath) ?: return

        if (!targetDir.exists()) targetDir.mkdirs()

        for (name in list) {
            val currentAssetPath = if (assetPath.isEmpty()) name else "$assetPath/$name"
            val subAssets = assetManager.list(currentAssetPath)
            
            if (subAssets != null && subAssets.isNotEmpty()) {
                // It's a directory
                syncAssetsRecursively(context, currentAssetPath, File(targetDir, name))
            } else {
                // It's a file
                if (name.endsWith(".png") || name.endsWith(".svg")) {
                    val targetFile = File(targetDir, name)
                    assetManager.open(currentAssetPath).use { input ->
                        FileOutputStream(targetFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }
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
        if (lastUpdateTime != lastSyncTime && !isKioskSynced) {
            android.util.Log.i("AssetHelper", "Refreshing kiosk config from assets (Installation changed)")
            try {
                com.retroplayarch.browser.retroplay.ConfigFileHelper.ensureKioskSource(context, force = true)
                prefs.edit()
                    .putLong("last_kiosk_sync_time", lastUpdateTime)
                    .apply()
                isKioskSynced = true
            } catch (e: Exception) {
                android.util.Log.e("AssetHelper", "Failed to sync kiosk config", e)
            }
        } else {
            isKioskSynced = true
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
        val lastOverlaySyncTime = prefs.getLong("last_overlay_sync_v2", -1L)

        // Sync if the app was reinstalled/updated (time changed)
        if (lastUpdateTime != lastOverlaySyncTime && !isOverlaySynced) {
            android.util.Log.i("AssetHelper", "Refreshing arcade overlays from assets (MIGRATION TO SAFE ZONE)")
            try {
                com.retroplayarch.browser.retroplay.AssetsDownloader.syncAllManagedOverlays(context)
                
                prefs.edit()
                    .putLong("last_overlay_sync_v2", lastUpdateTime)
                    .apply()
                isOverlaySynced = true
            } catch (e: Exception) {
                android.util.Log.e("AssetHelper", "Failed to sync arcade overlays", e)
            }
        } else {
            isOverlaySynced = true
        }
    }

    /**
     * Gets the absolute path to the internal logos directory.
     */
    fun getInternalLogoDir(context: Context): String {
        return File(context.filesDir, LOGO_DIR).absolutePath
    }
}
