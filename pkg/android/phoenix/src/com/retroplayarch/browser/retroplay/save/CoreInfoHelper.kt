package com.retroplayarch.browser.retroplay.save

import android.content.Context
import com.retroplayarch.browser.preferences.util.UserPreferences
import java.io.File
import com.retroplayarch.browser.preferences.util.ConfigFile

object CoreInfoHelper {
    
    private val coreNameCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private var cachedInfoPath: String? = null

    /**
     * Resolves the "Display Name" of a core (e.g. "FCEUmm") from its .so filename.
     * This is required because RetroArch sorts save states into folders named after the Display Name,
     * not the filename.
     *
     * @param context Application Context
     * @param coreFileName The filename of the core (e.g. "fceumm_libretro_android.so")
     * @return The Display Name (e.g. "FCEUmm") or null if not found.
     */
    fun getCoreDisplayName(context: Context, coreFileName: String): String? {
        if (coreFileName.isEmpty()) return null
        
        val nameOnly = File(coreFileName).name
        coreNameCache[nameOnly]?.let { return it }

        // PHOENIX: Diagnostic Trace
        // If this is called too often during sync, we need to know WHY.
        // android.util.Log.d("CoreInfoHelper", "Diagnostic Trace for $nameOnly", Throwable())

        synchronized(this) {
            // Double-check after lock
            coreNameCache[nameOnly]?.let { return it }

            val infoFile = getInfoFile(context, coreFileName) ?: return null
            val result = parseDisplayNameFromInfoFile(infoFile)
            
            if (result != null) {
                coreNameCache[nameOnly] = result
                android.util.Log.i("CoreInfoHelper", "Resolved Core [$coreFileName] -> Info: [${infoFile.name}] -> Name: [$result]")
            }
            
            return result
        }
    }

    fun getInfoFile(context: Context, coreFileName: String): File? {
        if (coreFileName.isEmpty()) return null
        
        // Handle full path input
        val nameOnly = File(coreFileName).name

        // 1. Determine Info Directory Path
        val infoPath = getInfoDirectoryPath(context)
        val infoDir = File(infoPath)

        if (!infoDir.exists() || !infoDir.isDirectory) {
            return null
        }

        // 2. Derive Info Filename
        // e.g. "fceumm_libretro_android.so" -> "fceumm_libretro.info"
        var baseName = nameOnly
            .removeSuffix(".so")
            .replace("_android", "")
        
        var infoFile = File(infoDir, "$baseName.info")
        if (infoFile.exists()) return infoFile

        // 3. Fallback: Try removing/adding "_libretro"
        if (baseName.endsWith("_libretro")) {
            val stripped = baseName.removeSuffix("_libretro")
            infoFile = File(infoDir, "$stripped.info")
            if (infoFile.exists()) return infoFile
        } else {
            infoFile = File(infoDir, "${baseName}_libretro.info")
            if (infoFile.exists()) return infoFile
        }

        // 4. Fallback: Try removing "lib" prefix
        // e.g. "libmame2003.so" -> "mame2003.info" or "mame2003_libretro.info"
        if (baseName.startsWith("lib")) {
            val stripped = baseName.substring(3)
            infoFile = File(infoDir, "$stripped.info")
            if (infoFile.exists()) return infoFile
            
            // Try adding _libretro suffix if it was JUST the core name
            infoFile = File(infoDir, "${stripped}_libretro.info")
            if (infoFile.exists()) return infoFile
            
            // Try removing _libretro from the remainder if it was "libmame2003_libretro"
            if (stripped.endsWith("_libretro")) {
                infoFile = File(infoDir, "${stripped.removeSuffix("_libretro")}.info")
                if (infoFile.exists()) return infoFile
            }
        }

        return null
    }

    private fun getInfoDirectoryPath(context: Context): String {
        cachedInfoPath?.let { return it }

        // Try to read from main config
        try {
            val configPath = UserPreferences.getDefaultConfigPath(context)
            val config = ConfigFile(configPath)
            val definedPath = config.getString("libretro_info_path")
            
            if (!definedPath.isNullOrEmpty() && definedPath != "default") {
                val path = definedPath.replace("\"", "")
                if (File(path).exists() && File(path).isDirectory) {
                    cachedInfoPath = path
                    return path
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Fallback default
        val fallback = "${context.applicationInfo.dataDir}/info"
        cachedInfoPath = fallback
        return fallback
    }

    /**
     * Parse all fields from an info file
     */
    fun parseInfoFile(file: File): Map<String, String> {
        val result = mutableMapOf<String, String>()
        if (!file.exists()) return result
        
        try {
            file.useLines { lines ->
                for (line in lines) {
                    val trimmed = line.trim()
                    if (trimmed.contains("=")) {
                         val parts = trimmed.split("=", limit = 2)
                         if (parts.size == 2) {
                             val key = parts[0].trim()
                             val value = parts[1].trim().replace("\"", "")
                             result[key] = value
                         }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return result
    }

    private fun parseDisplayNameFromInfoFile(file: File): String? {
        val info = parseInfoFile(file)
        // PHOENIX: RetroArch override folders usually match 'corename' or 'display_name'.
        // We return the raw name to ensure directory alignment with RetroArch's internal library_name.
        return info["corename"] ?: info["display_name"]
    }
}
