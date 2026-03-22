package com.retroplayarch.browser.retroplay.util

import android.net.Uri
import java.io.File
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * PhoenixScannerUtils - Centralized utilities for naming, hashing, and cleaning during ROM discovery.
 */
object PhoenixScannerUtils {

    /**
     * PHOENIX V47: Custom model for Coil to handle refresh triggers without 
     * using URL query parameters (which cause HWUI 'unimplemented' crashes).
     */
    data class MediaModel(val path: String, val refreshTrigger: Long)

    /**
     * Convert a local file path to a safe Coil model object.
     * Essential for handling filenames with spaces/periods and forcing refreshes safely.
     */
    fun toCoilModel(path: String, refreshTrigger: Long = 0L): Any {
        if (path.isEmpty()) return ""
        if (!path.startsWith("/")) {
            // If it's an asset or resource, we still wrap it if refresh is needed,
            // but usually assets/resources don't change at runtime.
            return path 
        }

        val file = File(path)
        if (!file.exists()) return ""

        // PHOENIX V47: Using a custom data class as the model.
        // Coil will use the data class's equals() and hashCode() for its memory cache key.
        // Since MediaModel includes refreshTrigger, changing the trigger will naturally
        // bypass the cache WITHOUT needing a URI query parameter.
        return MediaModel(path, refreshTrigger)
    }


    /**
     * Clean filename for display (strips regions, versions, extensions)
     */
    fun cleanFilename(name: String): String {
        var clean = name
        
        // 1. Strip common file extensions
        val extensions = listOf(".nes", ".sfc", ".smc", ".gb", ".gbc", ".gba", ".nds", ".n64", ".iso", ".bin", ".cue", ".zip", ".7z", ".chd", ".pbp", ".rvz", ".wua", ".cso")
        extensions.forEach { ext ->
            if (clean.lowercase().endsWith(ext)) {
                clean = clean.substring(0, clean.length - ext.length)
            }
        }

        // 2. Comprehensive Tag Stripping (Regions, Versions, Dumps)
        val regionKeywords = "USA|Japan|Europe|World|Asia|Korea|France|Germany|Italy|Spain|UK|Australia|Brazil|Canada|Netherlands|Sweden"
        val versionKeywords = "Rev|Beta|Demo|Alt|Hack|Proto|Sample|Dump|v[0-9]|Disc|Side|Bonus"
        val allKeywords = "$regionKeywords|$versionKeywords"
        
        val tagRegex = Regex("[\\(\\[][^\\)\\]]*(?:$allKeywords)[^\\)\\]]*[\\)\\]]", RegexOption.IGNORE_CASE)
        clean = clean.replace(tagRegex, "")
        
        // 3. Cleanup specific characters and whitespace
        // PHOENIX: Preserve underscores for Libretro naming (e.g. "Final Fantasy I _ II")
        clean = clean.replace("\\s+".toRegex(), " ")
        clean = clean.trim()
        
        return clean.ifEmpty { name }
    }

    /**
     * Clean for Search (Aggrressive stripping for API matching)
     */
    fun cleanForSearch(name: String): String {
        var clean = name.replace(Regex("[\\(\\[].*?[\\)\\]]"), "")
        
        val extensions = listOf(".nes", ".sfc", ".smc", ".gb", ".gbc", ".gba", ".nds", ".n64", ".iso", ".bin", ".cue", ".zip", ".7z", ".chd", ".pbp")
        extensions.forEach { ext ->
            if (clean.lowercase().endsWith(ext)) {
                clean = clean.substring(0, clean.length - ext.length)
            }
        }

        clean = clean.replace("&", "_")
        
        // PHOENIX: Modern Normalization (Numerals, Accents)
        val utils = com.retroplayarch.browser.retroplay.util.RomanNumeralUtils
        clean = utils.replaceRomanWithArabic(clean)
        clean = utils.deAccent(clean)
        
        clean = clean.replace("\\s+".toRegex(), " ")
        return clean.trim()
    }

    /**
     * Calculate CRC32 for ROM (with ZIP support and iNES header skipping)
     */
    suspend fun calculateCrc32(file: File): String = withContext(Dispatchers.IO) {
        return@withContext when (file.extension.lowercase()) {
            "zip" -> calculateZipCrc32(file)
            else -> calculateFileCrc32(file)
        }
    }

    private fun calculateZipCrc32(zipFile: File): String {
        try {
            ZipFile(zipFile).use { zip ->
                val firstEntry = zip.entries().asSequence()
                    .filter { !it.isDirectory }
                    .maxByOrNull { it.size } ?: return "DETECT"
                
                // If it's NOT a NES file, we can use the fast CRC from the ZIP header
                if (!firstEntry.name.endsWith(".nes", ignoreCase = true)) {
                    return "%08X".format(firstEntry.crc)
                }

                // For NES, we MUST skip the 16-byte header for RDB matching
                zip.getInputStream(firstEntry).use { input ->
                    val crc = CRC32()
                    val header = ByteArray(16)
                    val read = input.read(header)
                    if (read == 16 && header[0].toInt().toChar() == 'N' && header[1].toInt().toChar() == 'E' && 
                        header[2].toInt().toChar() == 'S' && header[3] == 0x1A.toByte()) {
                        // Header skipped
                    } else if (read > 0) {
                        crc.update(header, 0, read)
                    }

                    val buffer = ByteArray(8192)
                    var bytes: Int
                    while (input.read(buffer).also { bytes = it } != -1) {
                        crc.update(buffer, 0, bytes)
                    }
                    return "%08X".format(crc.value)
                }
            }
        } catch (e: Exception) {
            return "DETECT"
        }
    }

    private fun calculateFileCrc32(file: File): String {
        try {
            file.inputStream().use { input ->
                val crc = CRC32()
                if (file.extension.lowercase() == "nes") {
                    val header = ByteArray(16)
                    val read = input.read(header)
                    if (read == 16 && header[0].toInt().toChar() == 'N' && header[1].toInt().toChar() == 'E' && 
                        header[2].toInt().toChar() == 'S' && header[3] == 0x1A.toByte()) {
                        // Header skipped
                    } else if (read > 0) {
                        crc.update(header, 0, read)
                    }
                }

                val buffer = ByteArray(8192)
                var bytes: Int
                while (input.read(buffer).also { bytes = it } != -1) {
                    crc.update(buffer, 0, bytes)
                }
                return "%08X".format(crc.value)
            }
        } catch (e: Exception) {
            return "DETECT"
        }
    }

    /**
     * Calculate MD5 (with ZIP support)
     */
    suspend fun calculateMd5(file: File): String = withContext(Dispatchers.IO) {
        return@withContext when (file.extension.lowercase()) {
            "zip" -> calculateZipMd5(file)
            else -> calculateFileMd5(file)
        }
    }

    private fun calculateZipMd5(zipFile: File): String {
        try {
            ZipInputStream(zipFile.inputStream()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val digest = MessageDigest.getInstance("MD5")
                        val buffer = ByteArray(8192)
                        var read: Int
                        while (zis.read(buffer).also { read = it } != -1) {
                            digest.update(buffer, 0, read)
                        }
                        return digest.digest().joinToString("") { String.format("%02x", it) }
                    }
                    entry = zis.nextEntry
                }
            }
        } catch (e: Exception) {}
        return ""
    }

    private fun calculateFileMd5(file: File): String {
        try {
            val digest = MessageDigest.getInstance("MD5")
            val buffer = ByteArray(8192)
            file.inputStream().use { input ->
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { String.format("%02x", it) }
        } catch (e: Exception) {}
        return ""
    }

    /**
     * Clean ScreenScraper synopsis by stripping technical tags and signatures.
     */
    fun cleanSynopsis(text: String): String {
        if (text.isEmpty()) return ""
        
        var clean = text
        
        // 1. Strip common ScreenScraper technical tags
        val technicalTags = listOf(
            Regex("\\[Description\\]", RegexOption.IGNORE_CASE),
            Regex("\\[Technical Info\\]", RegexOption.IGNORE_CASE),
            Regex("\\(Source : .*?\\)", RegexOption.IGNORE_CASE),
            Regex("\\[ID: .*?\\]", RegexOption.IGNORE_CASE),
            Regex("---.*?---", RegexOption.DOT_MATCHES_ALL)
        )
        
        technicalTags.forEach { regex ->
            clean = clean.replace(regex, "")
        }
        
        // 2. Strip redundant prefixes
        val prefixes = listOf("Synopsis :", "Description :", "Genre :", "Date de sortie :", "Joueurs :")
        prefixes.forEach { prefix ->
            if (clean.trim().startsWith(prefix, ignoreCase = true)) {
                clean = clean.trim().substring(prefix.length).trim()
            }
        }
        
        // 3. Normalize whitespace and newlines
        clean = clean.replace("\r", "")
        clean = clean.replace("\n{3,}".toRegex(), "\n\n")
        clean = clean.trim()
        
        return clean
    }

    /**
     * PHOENIX: Sanitize name for thumbnail matching (RetroArch convention)
     * Replaces & * / : ` " < > ? \ | with _
     */
    fun sanitizeThumbnailName(name: String): String {
        return name.replace("[&*/:`\"<>?\\\\|]".toRegex(), "_").trim()
    }

    /**
     * Get the base name used for thumbnail matching.
     * Following RetroArch conventions: Exact ROM name or Label.
     */
    fun getThumbnailBaseName(path: String, label: String): String {
        // 1. Get exact filename from path (ignoring directory)
        val fullFilename = if (path.contains("#")) {
            path.substringAfterLast("#")
        } else {
            path.substringAfterLast("/")
        }
        
        // 2. Strip extension only (don't use cleanFilename here, it's too aggressive)
        val baseFromPath = if (fullFilename.contains(".")) {
            fullFilename.substringBeforeLast(".")
        } else {
            fullFilename
        }

        // PHOENIX: In Discovery, we want the ROM name.
        // If the label is different (e.g. from Scraping), it might also be valid.
        // We return the sanitized version of the most "specific" one.
        // For local discovery, the filename is the most reliable source for "exact match".
        return sanitizeThumbnailName(baseFromPath)
    }
}
