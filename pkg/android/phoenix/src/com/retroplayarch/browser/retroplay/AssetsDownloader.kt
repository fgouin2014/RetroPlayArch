package com.retroplayarch.browser.retroplay

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * Downloads and manages RetroArch assets (info files and databases)
 * from buildbot.libretro.com
 */
object AssetsDownloader {
    
    private const val TAG = "AssetsDownloader"
    private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    
    // BuildBot URLs
    private const val BUILDBOT_BASE = "https://buildbot.libretro.com/assets/frontend"
    private const val INFO_ZIP_URL = "$BUILDBOT_BASE/info.zip"
    
    // Database files to download
    private val DATABASE_FILES = listOf(
        "Nintendo - Game Boy.rdb",
        "Nintendo - Game Boy Advance.rdb",
        "Nintendo - Game Boy Color.rdb",
        "Nintendo - Nintendo Entertainment System.rdb",
        "Nintendo - Super Nintendo Entertainment System.rdb",
        "Nintendo - Nintendo 64.rdb",
        "Sega - Master System - Mark III.rdb",
        "Sega - Mega Drive - Genesis.rdb",
        "Sega - Game Gear.rdb",
        "Sony - PlayStation.rdb",
        "Atari - 2600.rdb",
        "Atari - 7800.rdb",
        "Atari - Lynx.rdb",
        "Bandai - WonderSwan.rdb",
        "Bandai - WonderSwan Color.rdb",
        "NEC - PC Engine - TurboGrafx 16.rdb",
        "SNK - Neo Geo Pocket.rdb",
        "SNK - Neo Geo Pocket Color.rdb"
    )
    
    /**
     * Reads a path from retroarch.cfg or returns default.
     */
    private fun getConfigPath(context: Context, key: String, defaultPath: String): String {
        try {
            // Use UserPreferences to find the authoritative config file
            val configPath = com.retroplayarch.browser.preferences.util.UserPreferences.getDefaultConfigPath(context)
            val cfgFile = File(configPath)
            
            if (cfgFile.exists()) {
                cfgFile.bufferedReader().use { reader ->
                    try {
                        var line = reader.readLine()
                        while (line != null) {
                            val trimmed = line.trim()
                            if (trimmed.startsWith(key) && trimmed.contains("=")) {
                                val parts = trimmed.split("=", limit = 2)
                                if (parts.size >= 2) {
                                    var value = parts[1].trim().trim('"')
                                    // Decode possible hex escaping (e.g. \x20)
                                    value = com.retroplayarch.browser.retroplay.ConfigFileHelper.decodeConfigValue(value) ?: value
                                    if (value.isNotEmpty()) return value
                                }
                            }
                            line = reader.readLine()
                        }
                    } catch (e: Exception) {
                        // ignore line errors
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error reading config for $key", e)
        }
        return defaultPath
    }

    /**
     * Returns the info files directory path
     */
    fun getInfoPath(context: Context): String {
        return getConfigPath(context, "libretro_info_path", "${context.applicationInfo.dataDir}/info")
    }
    
    /**
     * Returns the databases directory path
     */
    fun getDatabasePath(context: Context): String {
        // Note: RetroArch key is usually content_database_path or rdb_path, but often defaults.
        // For safety, keeping this one internal unless explicitly set.
        return "${context.applicationInfo.dataDir}/database/rdb"
    }
    
    /**
     * Returns the cheats directory path
     */
    fun getCheatsPath(context: Context): String {
        return getConfigPath(context, "cheat_database_path", "${context.applicationInfo.dataDir}/cheats")
    }
    
    /**
     * Returns the overlays directory path
     */
    fun getOverlaysPath(context: Context): String {
        val defaultExternal = context.getExternalFilesDir(null)?.absolutePath?.let { "$it/overlays" }
        return getConfigPath(context, "overlay_directory", defaultExternal ?: "${context.applicationInfo.dataDir}/overlays")
    }
    
    /**
     * Returns the shaders directory path
     */
    fun getShadersPath(context: Context): String {
        return getConfigPath(context, "video_shader_dir", "${context.applicationInfo.dataDir}/shaders/shaders_glsl")
    }
    
    /**
     * Returns the autoconfig directory path
     */
    fun getAutoconfigPath(context: Context): String {
        return getConfigPath(context, "joypad_autoconfig_dir", "${context.applicationInfo.dataDir}/autoconfig")
    }

    /**
     * Returns the assets (media) directory path
     */
    fun getAssetsPath(context: Context): String {
        return "${context.applicationInfo.dataDir}/assets"
    }
    
    /**
     * Downloads and extracts info.zip
     * @param progressCallback (progress: Int, status: String) -> Unit
     * @return true if successful
     */
    fun downloadInfoFiles(context: Context, progressCallback: (Int, String) -> Unit): Boolean {
        return try {
            val infoDir = File(getInfoPath(context))
            infoDir.mkdirs()
            
            progressCallback(0, "Connecting to buildbot...")
            val url = URL(INFO_ZIP_URL)
            val connection = url.openConnection() as HttpURLConnection
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            
            val totalSize = connection.contentLength
            progressCallback(10, "Downloading info.zip (${totalSize / 1024 / 1024} MB)...")
            
            val inputStream = connection.inputStream
            val zipStream = ZipInputStream(inputStream)
            
            var entry = zipStream.nextEntry
            var processedFiles = 0
            
            while (entry != null) {
                if (!entry.isDirectory && entry.name.endsWith(".info")) {
                    val fileName = File(entry.name).name
                    val outputFile = File(infoDir, fileName)
                    
                    FileOutputStream(outputFile).use { output ->
                        val buffer = ByteArray(8192)
                        var count: Int
                        while (zipStream.read(buffer).also { count = it } != -1) {
                            output.write(buffer, 0, count)
                        }
                    }
                    
                    processedFiles++
                    val progress = 10 + (processedFiles * 80 / 100) // Estimate
                    progressCallback(progress, "Extracted $fileName")
                }
                
                zipStream.closeEntry()
                entry = zipStream.nextEntry
            }
            
            zipStream.close()
            inputStream.close()
            
            // Save last update timestamp
            saveUpdateTimestamp(context, "info_last_update")
            
            progressCallback(100, "Info files updated!")
            Log.i(TAG, "Downloaded and extracted $processedFiles info files")
            true
            
        } catch (e: Exception) {
            Log.e(TAG, "Error downloading info files: ${e.message}", e)
            progressCallback(0, "Error: ${e.message}")
            false
        }
    }
    
    /**
     * Extracts bundled RDBs from APK assets (assets/rdb) to internal storage.
     * Use this instead of downloadDatabases if you have custom compiled RDBs bundled.
     */
    fun extractBundledDatabases(context: Context, progressCallback: (Int, String) -> Unit): Boolean {
        return try {
            val dbDir = File(getDatabasePath(context))
            dbDir.mkdirs()
            
            // List files in assets/rdb
            val assetFiles = context.assets.list("rdb") ?: emptyArray()
            
            if (assetFiles.isEmpty()) {
                progressCallback(0, "Error: No bundled RDBs found in APK")
                return false
            }
            
            progressCallback(0, "Found ${assetFiles.size} bundled databases...")
            
            var processedFiles = 0
            assetFiles.forEach { fileName ->
                if (fileName.endsWith(".rdb")) {
                    val outputFile = File(dbDir, fileName)
                    
                    context.assets.open("rdb/$fileName").use { input ->
                        outputFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                    
                    processedFiles++
                    val progress = (processedFiles * 100 / assetFiles.size).coerceAtMost(100)
                    progressCallback(progress, "Extracted $fileName")
                }
            }
            
            // Save last update timestamp
            saveUpdateTimestamp(context, "db_last_update")
            
            progressCallback(100, "Installed $processedFiles custom databases!")
            Log.i(TAG, "Extracted $processedFiles bundled database files")
            true
            
        } catch (e: Exception) {
            Log.e(TAG, "Error extracting bundled databases: ${e.message}", e)
            progressCallback(0, "Error: ${e.message}")
            false
        }
    }

    /**
     * Downloads and extracts database.zip
     * @param progressCallback (progress: Int, status: String) -> Unit
     * @return true if successful
     */
    fun downloadDatabases(context: Context, progressCallback: (Int, String) -> Unit): Boolean {
        return try {
            val dbDir = File(getDatabasePath(context))
            dbDir.mkdirs()
            
            progressCallback(0, "Connecting to buildbot...")
            val url = URL("$BUILDBOT_BASE/database-rdb.zip")
            val connection = url.openConnection() as HttpURLConnection
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.connectTimeout = 30000
            connection.readTimeout = 90000 // Longer timeout for large ZIP
            
            val responseCode = connection.responseCode
            if (responseCode != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "Failed to download database-rdb.zip: HTTP $responseCode")
                progressCallback(0, "Error: HTTP $responseCode")
                return false
            }
            
            val totalSize = connection.contentLength
            progressCallback(10, "Downloading database-rdb.zip (${totalSize / 1024 / 1024} MB)...")
            
            val inputStream = connection.inputStream
            val zipStream = ZipInputStream(inputStream)
            
            var entry = zipStream.nextEntry
            var processedFiles = 0
            
            while (entry != null) {
                if (!entry.isDirectory && entry.name.endsWith(".rdb")) {
                    val fileName = File(entry.name).name
                    val outputFile = File(dbDir, fileName)
                    
                    FileOutputStream(outputFile).use { output ->
                        val buffer = ByteArray(8192)
                        var count: Int
                        while (zipStream.read(buffer).also { count = it } != -1) {
                            output.write(buffer, 0, count)
                        }
                    }
                    
                    processedFiles++
                    val progress = 10 + (processedFiles * 85 / 50) // Estimate ~50 databases
                    progressCallback(progress.coerceAtMost(95), "Extracted $fileName")
                    Log.i(TAG, "Extracted: $fileName")
                }
                
                zipStream.closeEntry()
                entry = zipStream.nextEntry
            }
            
            zipStream.close()
            inputStream.close()
            
            // Save last update timestamp
            saveUpdateTimestamp(context, "db_last_update")
            
            progressCallback(100, "Extracted $processedFiles databases!")
            Log.i(TAG, "Downloaded and extracted $processedFiles database files")
            true
            
        } catch (e: Exception) {
            Log.e(TAG, "Error downloading databases: ${e.message}", e)
            progressCallback(0, "Error: ${e.message}")
            false
        }
    }

    // ... (Skipping downloadFile, helper methods) ...

    /**
     * Downloads and extracts cheats.zip
     */
    fun downloadCheats(context: Context, progressCallback: (Int, String) -> Unit): Boolean {
        return downloadAndExtractZip(
            context,
            "$BUILDBOT_BASE/cheats.zip",
            getCheatsPath(context),
            "cheats",
            "cheats_last_update",
            progressCallback
        )
    }
    
    /**
     * Downloads and extracts overlays.zip
     */
    fun downloadOverlays(context: Context, progressCallback: (Int, String) -> Unit): Boolean {
        return downloadAndExtractZip(
            context,
            "$BUILDBOT_BASE/overlays.zip",
            getOverlaysPath(context),
            "overlays",
            "overlays_last_update",
            progressCallback
        )
    }
    
    /**
     * Returns the shaders (slang) directory path
     */
    fun getSlangShadersPath(context: Context): String {
        return "${context.applicationInfo.dataDir}/shaders/shaders_slang"
    }

    /**
     * Returns the audio filters directory path
     */
    fun getAudioFiltersPath(context: Context): String {
        return "${context.applicationInfo.dataDir}/filters/audio"
    }

    /**
     * Returns the video filters directory path
     */
    fun getVideoFiltersPath(context: Context): String {
        return "${context.applicationInfo.dataDir}/filters/video"
    }
    
    // ... (existing methods)

    /**
     * Downloads and extracts shaders_glsl.zip
     */
    fun downloadShaders(context: Context, progressCallback: (Int, String) -> Unit): Boolean {
        return downloadAndExtractZip(
            context,
            "$BUILDBOT_BASE/shaders_glsl.zip",
            getShadersPath(context),
            "shaders",
            "shaders_last_update",
            progressCallback
        )
    }

    /**
     * Downloads and extracts shaders_slang.zip
     */
    fun downloadSlangShaders(context: Context, progressCallback: (Int, String) -> Unit): Boolean {
        return downloadAndExtractZip(
            context,
            "$BUILDBOT_BASE/shaders_slang.zip",
            getSlangShadersPath(context),
            "shaders_slang",
            "shaders_slang_last_update",
            progressCallback
        )
    }

    /**
     * Downloads and extracts audio_filters.zip
     */
    fun downloadAudioFilters(context: Context, progressCallback: (Int, String) -> Unit): Boolean {
        return downloadAndExtractZip(
            context,
            "$BUILDBOT_BASE/audio_filters.zip",
            getAudioFiltersPath(context),
            "audio_filters",
            "audio_filters_last_update",
            progressCallback
        )
    }

    /**
     * Downloads and extracts video_filters.zip
     */
    fun downloadVideoFilters(context: Context, progressCallback: (Int, String) -> Unit): Boolean {
        return downloadAndExtractZip(
            context,
            "$BUILDBOT_BASE/video_filters.zip",
            getVideoFiltersPath(context),
            "video_filters",
            "video_filters_last_update",
            progressCallback
        )
    }
    
    /**
     * Downloads and extracts autoconfig.zip
     */
    fun downloadAutoconfig(context: Context, progressCallback: (Int, String) -> Unit): Boolean {
        return downloadAndExtractZip(
            context,
            "$BUILDBOT_BASE/autoconfig.zip",
            getAutoconfigPath(context),
            "autoconfig",
            "autoconfig_last_update",
            progressCallback
        )
    }

    /**
     * Downloads and extracts assets.zip (branding, icons, etc)
     */
    fun downloadAssets(context: Context, progressCallback: (Int, String) -> Unit): Boolean {
        return downloadAndExtractZip(
            context,
            "$BUILDBOT_BASE/assets.zip",
            getAssetsPath(context),
            "assets",
            "assets_last_update",
            progressCallback
        )
    }
    
    /**
     * Generic function to download and extract a ZIP file
     */
    private fun downloadAndExtractZip(
        context: Context,
        zipUrl: String,
        destinationPath: String,
        assetName: String,
        timestampKey: String,
        progressCallback: (Int, String) -> Unit
    ): Boolean {
        return try {
            val destDir = File(destinationPath)
            destDir.mkdirs()
            
            progressCallback(0, "Connecting to buildbot...")
            val url = URL(zipUrl)
            val connection = url.openConnection() as HttpURLConnection
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.connectTimeout = 30000
            connection.readTimeout = 120000 // 2 minutes for large files
            
            val responseCode = connection.responseCode
            if (responseCode != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "Failed to download $zipUrl: HTTP $responseCode")
                progressCallback(0, "Error: HTTP $responseCode")
                return false
            }
            
            val totalSize = connection.contentLength
            progressCallback(10, "Downloading $assetName (${totalSize / 1024 / 1024} MB)...")
            
            val inputStream = connection.inputStream
            val zipStream = ZipInputStream(inputStream)
            
            var entry = zipStream.nextEntry
            var processedFiles = 0
            
            while (entry != null) {
                if (!entry.isDirectory) {
                    val fileName = entry.name
                    val outputFile = File(destDir, fileName)
                    
                    // Create parent directories if needed
                    outputFile.parentFile?.mkdirs()
                    
                    FileOutputStream(outputFile).use { output ->
                        val buffer = ByteArray(8192)
                        var count: Int
                        while (zipStream.read(buffer).also { count = it } != -1) {
                            output.write(buffer, 0, count)
                        }
                    }
                    
                    processedFiles++
                    if (processedFiles % 100 == 0) { // Update progress every 100 files to avoid flooding UI
                        val progress = 10 + (processedFiles * 85 / 5000).coerceAtMost(85) // Estimate 5k files for 85%
                        progressCallback(progress, "Extracted $processedFiles files...")
                    }
                }
                
                zipStream.closeEntry()
                entry = zipStream.nextEntry
            }
            
            zipStream.close()
            inputStream.close()
            
            // Save last update timestamp
            saveUpdateTimestamp(context, timestampKey)
            
            progressCallback(100, "Extracted $processedFiles files!")
            Log.i(TAG, "Downloaded and extracted $processedFiles files for $assetName")
            true
            
        } catch (e: Exception) {
            Log.e(TAG, "Error downloading $assetName: ${e.message}", e)
            progressCallback(0, "Error: ${e.message}")
            false
        }
    }

    fun getLastUpdateTime(context: Context, key: String): Long {
        val prefs = context.getSharedPreferences("retroplay_assets", Context.MODE_PRIVATE)
        return prefs.getLong(key, 0)
    }

    private fun saveUpdateTimestamp(context: Context, key: String) {
        val prefs = context.getSharedPreferences("retroplay_assets", Context.MODE_PRIVATE)
        prefs.edit().putLong(key, System.currentTimeMillis()).apply()
    }

    /**
     * Ensures the arcade-auto overlays (13 .cfg files) are extracted from APK assets
     * to the internal overlays directory.
     */
    fun ensureArcadeAutoOverlays(context: Context) {
        try {
            val overlaysDir = getOverlaysPath(context)
            val targetDir = File(overlaysDir, "gamepads/arcade-auto")
            
            if (!targetDir.exists()) targetDir.mkdirs()

            // List of files to extract
            val files = mutableListOf("arcade-auto.cfg", "neogeo.cfg")
            for (i in 1..6) {
                files.add("landscape-${i}b.cfg")
                files.add("portrait-${i}b.cfg")
            }

            files.forEach { fileName ->
                val targetFile = File(targetDir, fileName)
                
                if (fileName == "arcade-auto.cfg") {
                    // Logic: Instead of a broken retroarch config overriding marker, we make it
                    // a direct copy of landscape-6b.cfg so it functions perfectly as a default fallback
                    context.assets.open("overlays/gamepads/arcade-auto/landscape-6b.cfg").use { input ->
                        targetFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                } else {
                    context.assets.open("overlays/gamepads/arcade-auto/$fileName").use { input ->
                        targetFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }
            
            // Also ensure images directory exists
            val imgDir = File(targetDir, "img")
            if (!imgDir.exists()) {
                imgDir.mkdirs()
                // Scan assets for images
                val assetImgPath = "overlays/gamepads/arcade-auto/img"
                context.assets.list(assetImgPath)?.forEach { imgName ->
                    val targetImg = File(imgDir, imgName)
                    context.assets.open("$assetImgPath/$imgName").use { input ->
                        targetImg.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }

            Log.i(TAG, "Successfully validated/extracted arcade-auto assets.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to extract arcade-auto overlays", e)
        }
    }

    /**
     * Ensures the standard unified arcade overlay (arcade-cycler/arcade.cfg) is extracted.
     */
    fun ensureArcadeCycler(context: Context) {
        try {
            val overlaysDir = getOverlaysPath(context)
            val targetDir = File(overlaysDir, "gamepads/arcade-cycler")
            
            if (!targetDir.exists()) targetDir.mkdirs()

            // Main config
            val targetFile = File(targetDir, "arcade-cycle.cfg")
            context.assets.open("overlays/gamepads/arcade/arcade-cycle.cfg").use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            // Images
            val imgDir = File(targetDir, "img")
            if (!imgDir.exists()) imgDir.mkdirs()
            val assetImgPath = "overlays/gamepads/arcade/img"
            context.assets.list(assetImgPath)?.forEach { imgName ->
                val targetImg = File(imgDir, imgName)
                context.assets.open("$assetImgPath/$imgName").use { input ->
                    targetImg.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
            Log.i(TAG, "Successfully validated/extracted arcade cycler assets.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to extract arcade cycler", e)
        }
    }

    /**
     * Ensures all RetroPlay arcade overlays (Master + retroplay-0 to 6)
     * are extracted from APK assets to the internal overlaps directory.
     */
    fun ensureArcadeRetroPlayOverlays(context: Context) {
        try {
            val overlaysDir = getOverlaysPath(context)
            val targetDir = File(overlaysDir, "gamepads/arcade-retroplay")
            
            if (!targetDir.exists()) targetDir.mkdirs()

            // List of config files to extract (Master + 0 to 6 buttons + Menu-only versions)
            val configs = listOf(
                "arcade-retroplay.cfg",
                "retroplay-00.cfg", "retroplay-0.cfg", "retroplay-1.cfg", "retroplay-2.cfg",
                "retroplay-3.cfg", "retroplay-4.cfg", "retroplay-5.cfg", "retroplay-6.cfg",
                "retroplay-0-menu.cfg", "retroplay-1-menu.cfg", "retroplay-2-menu.cfg",
                "retroplay-3-menu.cfg", "retroplay-4-menu.cfg", "retroplay-5-menu.cfg",
                "retroplay-6-menu.cfg"
            )

            val assetPath = "overlays/gamepads/arcade-retroplay"
            configs.forEach { fileName ->
                val targetFile = File(targetDir, fileName)
                try {
                    context.assets.open("$assetPath/$fileName").use { input ->
                        targetFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Optional overlay asset missing: $fileName")
                }
            }
            
            // Extract the images
            val imgDir = File(targetDir, "img")
            if (!imgDir.exists()) imgDir.mkdirs()
            
            val assetImgPath = "overlays/gamepads/arcade-retroplay/img"
            context.assets.list(assetImgPath)?.forEach { imgName ->
                val targetImg = File(imgDir, imgName)
                try {
                    context.assets.open("$assetImgPath/$imgName").use { input ->
                        targetImg.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to extract overlay image: $imgName")
                }
            }

            Log.i(TAG, "Successfully validated/extracted arcade-retroplay assets.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to extract arcade-retroplay overlays", e)
        }
    }
}
