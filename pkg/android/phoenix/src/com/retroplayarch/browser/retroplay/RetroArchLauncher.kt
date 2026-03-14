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
            
            // RetroArch supports "ROM" extra as a path OR content URI string
            // For FileProvider interoperability, we pass the URI string if possible,
            // or the absolute path if it is a raw file path that RA can read directly.
            // Given robust FileProvider support is requested:
            intent.setDataAndType(romUri, "application/octet-stream") // Standard VIEW action
            intent.putExtra(EXTRA_ROM, romFile.absolutePath) // Legacy Path fallback
            
            // 2. Handle Core
            // PHOENIX: Ensure the core path is absolute. If a filename is passed, resolve it.
            var resolvedCorePath = corePath
            if (!File(resolvedCorePath).isAbsolute || !File(resolvedCorePath).exists()) {
                val coreId = File(corePath).nameWithoutExtension.removeSuffix("_libretro_android").removeSuffix("_libretro")
                val foundPath = com.retroplayarch.browser.retroplay.CoreDownloader.findCorePath(context, coreId)
                if (foundPath != null) {
                    resolvedCorePath = foundPath
                    Log.i(TAG, "Resolved relative core '$corePath' to absolute: $resolvedCorePath")
                }
            }
            intent.putExtra(EXTRA_LIBRETRO, resolvedCorePath)

            // 3. Handle SaveState
            if (statePath != null) {
                // VALIDATION: Strict Core Mapping Check
                validateStatePath(corePath, statePath)

                val stateFile = File(statePath)
                if (stateFile.exists()) {
                    // Pass Absolute Path (Native code often prefers path)
                    intent.putExtra(EXTRA_SAVESTATE, stateFile.absolutePath)
                    Log.d(TAG, "Attached SAVESTATE extra: ${stateFile.absolutePath}")
                } else {
                    Log.w(TAG, "SaveState file not found: $statePath")
                }
            }
            
            // 4. Handle Config Overrides

            // PHOENIX: Smart Overlay Application
            // Apply overlay to the specific game override file (for native RA persistence)
            com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.ensureLoaded(context)
            com.retroplayarch.browser.retroplay.ConfigFileHelper.applySmartOverlayToOverride(context, resolvedCorePath, romPath)

            // PHOENIX: Isolated Runtime Configuration
            // Instead of mutating the shared main config, we generate a transient fused config.
            val finalConfig = if (configFile != null) {
                configFile
            } else {
                val prefs = context.getSharedPreferences("RetroPlayPrefs", Context.MODE_PRIVATE)
                val kioskEnabled = prefs.getBoolean("kiosk_mode_enabled", true)
                // Pass romPath and corePath to ensure overlay is injected into the runtime config
                com.retroplayarch.browser.retroplay.ConfigFileHelper.generateRuntimeConfig(
                    context, 
                    kioskEnabled = kioskEnabled,
                    romPath = romPath,
                    coreName = resolvedCorePath
                )
            }
            intent.putExtra(EXTRA_CONFIGFILE, finalConfig)
            Log.d(TAG, "Using Isolated Config (Kiosk: ${!finalConfig.contains("retroarch.cfg")}): $finalConfig")

            // 5. Standard Environment Extras (Required for Path Detection)
            Log.d(TAG, "Environment: Process is 64-bit: ${android.os.Process.is64Bit()}")
            Log.d(TAG, "Launching Component: $TARGET_ACTIVITY")
            Log.d(TAG, "Core Path: $corePath (Exists: ${File(corePath).exists()})")
            Log.d(TAG, "ROM Path: $romPath")

            val appInfo = context.applicationInfo
            intent.putExtra("DATADIR", appInfo.dataDir)
            intent.putExtra("APK", appInfo.sourceDir)
            intent.putExtra("SDCARD", android.os.Environment.getExternalStorageDirectory().absolutePath)
            intent.putExtra("EXTERNAL", context.getExternalFilesDir(null)?.parentFile?.absolutePath)
            intent.putExtra("IME", android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD))

            // FORCE RELOAD: Ensure RetroArch restarts to pick up new Overrides (like Overlay changes)
            // even if the ROM/Core hasn't changed.
            intent.putExtra("FORCE_RELOAD", true)

            // CRITICAL: Pre-set running flag to prevent MainActivity from unlocking Kiosk
            // if it resumes during the transition.
            com.retroplayarch.browser.retroactivity.RetroActivityFuture.isRunning = true

            Log.d(TAG, "Launching RetroArc via Intent: ROM=$romPath, Core=$corePath, State=$statePath")
            context.startActivity(intent)

        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch RetroArch", e)
            // Re-throw to let the caller (Activity) handle UI feedback
            throw e
        }
    }

    private fun validateStatePath(corePath: String, statePath: String) {
        try {
            // Extract key: remove extension and _android suffix
            // Example: "snes9x_libretro_android.so" -> "snes9x_libretro"
            var coreKey = File(corePath).nameWithoutExtension
            if (coreKey.endsWith("_android")) {
                coreKey = coreKey.substringBeforeLast("_android")
            }
            // StrictCoreMapping keys usually have _libretro.
            
            val expectedDir = com.retroplayarch.browser.retroplay.save.StrictCoreMapping.MAP[coreKey]
            
            if (expectedDir != null) {
                // Check if statePath contains the expected directory name
                // We use path separators to avoid partial matching (e.g. "nes" matching "snes")
                // But simplified check is safer for now.
                if (!statePath.contains("/$expectedDir", ignoreCase = true)) {
                     throw IllegalArgumentException("Validation 10X Warning: State file is not in the expected '$expectedDir' folder for this core.")
                }
            } else {
                Log.w(TAG, "No Strict Mapping found for core: $coreKey. Skipping validation.")
            }
            
        } catch (e: IllegalArgumentException) {
            throw e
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
