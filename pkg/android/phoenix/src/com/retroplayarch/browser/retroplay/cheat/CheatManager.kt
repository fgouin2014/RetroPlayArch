package com.retroplayarch.browser.retroplay.cheat

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Manages cheat codes for RetroPlay.
 * Implements Copy-on-Write strategy: reads from user folder first, then system (assets).
 * Writes ONLY to user folder.
 */
object CheatManager {
    private const val TAG = "CheatManager"

    enum class CheatType { RETROARCH, USER }

    data class Cheat(
        val index: Int,
        val description: String,
        val code: String,
        var enabled: Boolean,
        val type: CheatType
    )

    // Paths
    private fun getDataDir(context: Context) = context.applicationInfo.dataDir
    // Unified Directory: Config-Aware via AssetsDownloader (retroarch.cfg)
    private fun getCheatsDir(context: Context): File {
        val path = com.retroplayarch.browser.retroplay.AssetsDownloader.getCheatsPath(context)
        return File(path)
    }
    // User Directory: Where we store custom user cheats separately
    private fun getUserDir(context: Context) = File("${getDataDir(context)}/cheats_user")

    /**
     * Finds the REFERENCE cheat file (Read-Only Source).
     * Checks Internal then External.
     */
    fun findReferenceCheatFile(context: Context, systemName: String, gameName: String): File? {
        val cheatsDir = File(getCheatsDir(context), systemName)
        val variants = getVariants(gameName)

        Log.d(TAG, "Searching for REF cheats. System: $systemName, Game: $gameName")

        // 1. Internal
        if (cheatsDir.exists()) {
             val match = searchRecursively(cheatsDir, variants)
             if (match != null) {
                 Log.d(TAG, "Found REF Cheat File (Internal): ${match.absolutePath}")
                 return match
             }
        }
        
        // 2. Fallback: External Storage
        val externalCheatsDir = File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/cheats/$systemName")
        if (externalCheatsDir.exists()) {
             val match = searchRecursively(externalCheatsDir, variants)
             if (match != null) {
                 Log.d(TAG, "Found REF Cheat File (External): ${match.absolutePath}")
                 return match
             }
        }

        return null
    }

    /**
     * Finds the USER cheat file (Writable).
     * Saved in internal/cheats_user/System/SANITIZED_NAME.cht
     */
    fun findUserCheatFile(context: Context, systemName: String, gameName: String): File {
        val userDir = File(getUserDir(context), systemName)
        if (!userDir.exists()) userDir.mkdirs()
        
        // Use sanitized name for user file to avoid file system issues
        val sanitized = gameName.replace(Regex("[^a-zA-Z0-9 -]"), "").trim()
        return File(userDir, "$sanitized.cht")
    }

    private fun getVariants(gameName: String): List<String> {
        return listOf(
            gameName,
            gameName.replace(Regex("\\(.*\\)"), "").trim(), // Remove (Region)
            gameName.replace(Regex("\\[.*\\]"), "").trim()  // Remove [Hack]
        )
    }

    /**
     * Scans for all available cheat file VARIANTS in the repository.
     * Checks Internal (Assets) and External (retroplayarch/cheats).
     */
    fun findCheatVariants(context: Context, systemName: String, gameName: String): List<File> {
        val rootDirs = listOf(
            File(getCheatsDir(context), systemName),
            File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/cheats/$systemName")
        )
        
        val variants = mutableListOf<File>()
        val baseName = gameName.replace(Regex("\\(.*\\)"), "").trim() // Strict base name

        for (cheatsDir in rootDirs) {
            if (cheatsDir.exists()) {
                 cheatsDir.walk().maxDepth(1).forEach { file ->
                     if (file.isFile && file.extension == "cht") {
                         // Include ALL matching files as sources, even exact match
                         if (file.name.startsWith(baseName, ignoreCase = true)) {
                             // Avoid duplicates if same file exists in both (prioritize internal first? or just add all)
                             // Since they are different paths, let's keep all but maybe use absolute path as key?
                             // But we display just file name in UI. If duplicates exist, it might be confusing.
                             // Let's add if not already in list by Name.
                             if (variants.none { it.name == file.name }) {
                                 variants.add(file)
                             }
                         }
                     }
                 }
            }
        }
        return variants.sortedBy { it.name }
    }

    /**
     * Installs a specific source file as the ACTIVE cheat file.
     * effectively: cp sourceFile -> {cheats}/{system}/{gameName}.cht
     */
    fun installVariant(context: Context, systemName: String, gameName: String, sourceFile: File): String? {
        val cheats = parseCheats(sourceFile, CheatType.RETROARCH)
        // enabling all typically isn't desired for a whole repo file, but let's keep them disabled by default
        // The parser keeps the state from the file.
        
        return installFinalList(context, systemName, gameName, cheats)
    }

    private fun searchRecursively(directory: File, variants: List<String>): File? {
        var foundFile: File? = null
        val baseName = variants.last()

        directory.walk().maxDepth(3).forEach { file ->
            if (foundFile != null) return@forEach
            if (file.isFile && file.extension == "cht") {
                val nameNoExt = file.nameWithoutExtension
                // Exact Match
                if (variants.any { it.equals(nameNoExt, ignoreCase = true) }) {
                    foundFile = file
                }
                // Fuzzy Match
                else if (baseName.length > 3 && nameNoExt.startsWith(baseName, ignoreCase = true)) {
                    val suffix = nameNoExt.substring(baseName.length)
                    // Ensure full word match (e.g. "Game" matches "Game (USA)" but not "Game 2")
                    if (suffix.isEmpty() || suffix.first() == ' ' || suffix.first() == '(' || suffix.first() == '[') {
                        foundFile = file
                    }
                }
            }
        }
        return foundFile
    }

    /**
     * Parses cheats from a file. Assigns the given type.
     */
    fun parseCheats(file: File, type: CheatType): List<Cheat> {
        if (!file.exists()) return emptyList()
        return try {
            parseCheats(file.inputStream(), type)
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing cheats from ${file.name}", e)
            emptyList()
        }
    }

    /**
     * Parses cheats from an InputStream (Platform Agnostic).
     */
    fun parseCheats(inputStream: java.io.InputStream, type: CheatType): List<Cheat> {
        val cheats = mutableListOf<Cheat>()
        
        try {
            inputStream.bufferedReader().use { reader -> 
                val lines = reader.readLines()
                val cheatMap = mutableMapOf<Int, MutableMap<String, String>>()

                for (line in lines) {
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) continue

                    // Regex: cheatX_prop = "value" OR cheatX_prop = value
                    val match = Regex("""cheat(\d+)_(\w+)\s*=\s*(?:"([^"]*)"|(\S+))""").find(trimmed)
                    if (match != null) {
                        val index = match.groupValues[1].toInt()
                        val prop = match.groupValues[2]
                        val value = match.groupValues[3].ifEmpty { match.groupValues[4] }
                        
                        cheatMap.getOrPut(index) { mutableMapOf() }[prop] = value
                    }
                }

                cheatMap.keys.sorted().forEach { index ->
                    val props = cheatMap[index]!!
                    val desc = props["desc"] ?: "Unknown Cheat"
                    val code = props["code"] ?: ""
                    val enabled = props["enable"]?.toBoolean() ?: false

                    if (code.isNotEmpty()) {
                        cheats.add(Cheat(index, desc, code, enabled, type))
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing cheat stream", e)
        }
        return cheats
    }

    /**
     * Saves User Cheats to separate file (Internal Storage).
     */
    fun saveUserCheats(context: Context, systemName: String, gameName: String, cheats: List<Cheat>) {
        val userFile = findUserCheatFile(context, systemName, gameName)
        val userCheats = cheats.filter { it.type == CheatType.USER }
        
        try {
            if (userCheats.isEmpty()) {
                if (userFile.exists()) userFile.delete()
                return
            }

            userFile.bufferedWriter().use { writer ->
                writer.write("cheats = ${userCheats.size}\n")
                userCheats.forEachIndexed { i, cheat ->
                    writer.write("cheat${i}_desc = \"${cheat.description.replace("\"", "'")}\"\n")
                    writer.write("cheat${i}_code = \"${cheat.code.replace("\"", "")}\"\n")
                    writer.write("cheat${i}_enable = ${cheat.enabled}\n")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error saving user cheats", e)
        }
    }

    /**
     * Installs the FINAL LIST (Merged) to the Active Directory for RetroArch.
     * This combines Reference and User cheats into one physical file that RetroArch loads.
     */
    fun installFinalList(context: Context, systemName: String, gameName: String, 
                       finalCheats: List<Cheat>, targetFilename: String? = null): String? {
        
        val cheatsDir = File(getCheatsDir(context), systemName)
        if (!cheatsDir.exists()) cheatsDir.mkdirs()
        
        // If targetFilename is not provided, use gameName.cht
        val actualTargetName = targetFilename ?: "$gameName.cht"
        val targetFile = File(cheatsDir, actualTargetName)

        try {
            // Delete old to avoid corruption
            if (targetFile.exists()) targetFile.delete()

            targetFile.bufferedWriter().use { writer ->
                writer.write("cheats = ${finalCheats.size}\n")
                finalCheats.forEachIndexed { i, cheat ->
                    val safeDesc = cheat.description.replace("\"", "'")
                    val safeCode = cheat.code.replace("\"", "")
                    
                    writer.write("cheat${i}_desc = \"${safeDesc}\"\n")
                    writer.write("cheat${i}_code = \"${safeCode}\"\n")
                    writer.write("cheat${i}_enable = ${cheat.enabled}\n")
                    writer.write("\n")
                }
            }
            return targetFile.absolutePath
        } catch (e: Exception) {
            return "Error: ${e.message}"
        }
    }
}
