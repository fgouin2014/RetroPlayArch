package com.retroplayarch.browser.retroplay

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File

object RetroArchLauncher {

    private const val TAG = "RetroArchLauncher"
    // Use dynamic Authority to match Manifest's ${applicationId}.fileprovider
    private const val AUTHORITY = "${com.retroplayarch.BuildConfig.APPLICATION_ID}.fileprovider"

    // RetroArch specific Extras
    private const val EXTRA_ROM = "ROM"
    private const val EXTRA_LIBRETRO = "LIBRETRO"
    private const val EXTRA_SAVESTATE = "SAVESTATE"
    private const val EXTRA_CONFIGFILE = "CONFIGFILE"
    private const val EXTRA_VIDEO_NOTCH = "VIDEO_NOTCH_OVERRIDE"
    
    // Target Activity
    private const val TARGET_ACTIVITY = "com.retroplayarch.browser.retroactivity.RetroActivityFuture"

    /**
     * Launches RetroArch with specific content and an optional savestate.
     * Uses FileProvider to grant read access to the files.
     */
    suspend fun launch(
        context: Context,
        romPath: String,
        corePath: String,
        coreName: String? = null,
        statePath: String? = null,
        configFile: String? = null
    ) {
        try {
            val intent = Intent()
            intent.setClassName(context, TARGET_ACTIVITY)
            // intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) - Removed for integrated task behavior
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

            // 1. Handle ROM (Content)
            val romFile = File(romPath)
            val romUri = getUriForFile(context, romFile)
            
            // RetroArch for Android strongly expects the ROM via setData() for many cores
            intent.setDataAndType(romUri, "application/octet-stream")
            intent.putExtra(EXTRA_ROM, romFile.absolutePath)
            
            Log.i(TAG, "Preparing Intent for: ${romFile.name}")
            
            // 2. Handle Core
            // PHOENIX: Ensure the core path is absolute. If a filename is passed, resolve it.
            var resolvedCorePath = corePath
            if (!File(resolvedCorePath).isAbsolute || !File(resolvedCorePath).exists()) {
                // Use getCoreId (lowercase) to ensure we can hit CoreDownloader / StrictMapping
                val coreId = coreName ?: try { com.retroplayarch.browser.retroplay.ConfigFileHelper.getCoreId(context, corePath).lowercase() } catch(e: Exception) { corePath.lowercase() }
                
                Log.d(TAG, "Attempting to resolve core ID: $coreId (Original: $corePath)")
                
                if (coreId.isNotEmpty() && coreId != "Unknown") {
                    val foundPath = com.retroplayarch.browser.retroplay.CoreDownloader.findCorePath(context, coreId)
                    if (foundPath != null) {
                        resolvedCorePath = foundPath
                        Log.i(TAG, "Successfully resolved core '$coreId' to: $resolvedCorePath")
                    } else {
                        Log.w(TAG, "COULD NOT RESOLVE Core ID '$coreId' to a physical file! Launch might fail.")
                    }
                }
            }
            
            // Safety Check: If it's still not absolute, it's a guaranteed failure for the native engine
            if (!File(resolvedCorePath).isAbsolute) {
                Log.e(TAG, "CRITICAL: Sending non-absolute LIBRETRO path: $resolvedCorePath. This will likely cause a RetroArch crash or Black Screen.")
            }
            
            intent.putExtra(EXTRA_LIBRETRO, resolvedCorePath)

            
            // 3. Handle SaveState
            if (statePath != null) {
                validateStatePath(context, resolvedCorePath, statePath)
                val stateFile = File(statePath)
                if (stateFile.exists()) {
                    intent.putExtra(EXTRA_SAVESTATE, stateFile.absolutePath)
                }
            }
            
            // 4. Handle Config
            val finalConfig = if (configFile != null) {
                configFile
            } else {
                val prefs = context.getSharedPreferences("RetroPlayPrefs", Context.MODE_PRIVATE)
                val kioskEnabled = prefs.getBoolean("kiosk_mode_enabled", true)
                // PHOENIX: Using forceIsolated = true to bypass corrupted main configs
                com.retroplayarch.browser.retroplay.ConfigFileHelper.generateRuntimeConfig(
                    context, 
                    kioskEnabled = kioskEnabled,
                    romPath = romPath,
                    coreName = resolvedCorePath,
                    forceIsolated = true
                )
            }
            intent.putExtra(EXTRA_CONFIGFILE, finalConfig)

            // LOG FUSED CONFIG SUMMARY (First 50 lines for inspection)
            try {
                val configContent = File(finalConfig).readLines().take(50).joinToString("\n")
                Log.i(TAG, "--- Fused Config Content (Isolation: true) ---")
                Log.i(TAG, configContent)
                Log.i(TAG, "---------------------------------------------")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to read fused config for logging", e)
            }

            // 5. LEGACY ENVIRONMENT EXTRAS (Critical for Native Engine)
            val appInfo = context.applicationInfo
            val dataDir = appInfo.dataDir
            
            // PHOENIX: Redirection to "Safe Zone" (Android/data/com.retroplayarch/files)
            // This is ALWAYS writable by the native activity and avoids Scoped Storage SIGSEGVs.
            val safeExternalPath = context.getExternalFilesDir(null)?.absolutePath 
                                   ?: (android.os.Environment.getExternalStorageDirectory().absolutePath + "/Android/data/" + context.packageName + "/files")
                               
            intent.putExtra("DATADIR", dataDir)
            intent.putExtra("APK", appInfo.sourceDir)
            intent.putExtra("SDCARD", safeExternalPath)
            intent.putExtra("EXTERNAL", safeExternalPath)
            
            val ime = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)
            intent.putExtra("IME", ime)
            intent.putExtra("FORCE_RELOAD", true)

            // PHOENIX: Notch Override Optimization. 
            // Read it once in the main process to avoid I/O blocking in the emulator's onCreate/onResume.
            val notchEnabled = com.retroplayarch.browser.retroplay.ConfigFileHelper.readConfigValue(context, "video_notch_write_over_enable") == "true"
            intent.putExtra(EXTRA_VIDEO_NOTCH, notchEnabled)

            // LOG EXTRAS for Forensic Audit
            Log.i(TAG, "--- Intent Extras Audit ---")
            Log.i(TAG, "  ROM: ${intent.getStringExtra("ROM")}")
            Log.i(TAG, "  LIBRETRO: ${intent.getStringExtra("LIBRETRO")}")
            Log.i(TAG, "  CONFIGFILE: ${intent.getStringExtra("CONFIGFILE")}")
            Log.i(TAG, "  DATADIR: ${intent.getStringExtra("DATADIR")}")
            Log.i(TAG, "  EXTERNAL: ${intent.getStringExtra("EXTERNAL")}")
            Log.i(TAG, "  SDCARD: ${intent.getStringExtra("SDCARD")}")
            Log.i(TAG, "---------------------------")

            context.startActivity(intent)

        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch RetroArch", e)
            // Re-throw to let the caller (Activity) handle UI feedback
            throw e
        }
    }

    private fun validateStatePath(context: Context, corePath: String, statePath: String) {
        try {
            // PHOENIX: Use unified Core ID resolution to handle both absolute paths and IDs
            // Passing context allows for .info file lookup (Stage 1)
            val coreKey = com.retroplayarch.browser.retroplay.ConfigFileHelper.getCoreId(context, corePath)
            
            val expectedDir = com.retroplayarch.browser.retroplay.save.StrictCoreMapping.MAP[coreKey]
            
            if (expectedDir != null) {
                // PHOENIX: Case-insensitive check to avoid mismatch between core internal name and filesystem
                if (!statePath.contains("/$expectedDir/", ignoreCase = true)) {
                    Log.w(TAG, "Validation Warning: State path '$statePath' does not contain directory '$expectedDir'")
                    // DONT THROW: Soft warning to allow manual user setups
                } else {
                    Log.i(TAG, "Validation Passed: State is in correct folder '$expectedDir'")
                }
            } else {
                Log.d(TAG, "No Strict Mapping found for core ID: $coreKey. Skipping validation.")
            }
            
        } catch (e: Exception) {
            Log.w(TAG, "Validation check failed with error", e)
        }
    }

    private fun getUriForFile(context: Context, file: File): Uri? {
        return try {
            FileProvider.getUriForFile(context, AUTHORITY, file)
        } catch (e: Exception) {
            Log.w(TAG, "Could not create Content URI for ${file.absolutePath}. Falling back to file path.", e)
            Uri.fromFile(file)
        }
    }
}
