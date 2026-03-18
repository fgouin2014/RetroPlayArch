package com.retroplayarch.browser.retroplay.util

import java.io.File
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * ScannerUtils - Centralized utilities for naming, hashing, and cleaning during ROM discovery.
 */
object ScannerUtils {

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
        clean = clean.replace("_", " ")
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

        clean = clean.replace("_", " ")
        clean = clean.replace("&", "and")
        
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
                    if (read == 16 && header[0] == 'N'.code.toByte() && header[1] == 'E'.code.toByte() && 
                        header[2] == 'S'.code.toByte() && header[3] == 0x1A.toByte()) {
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
                    if (read == 16 && header[0] == 'N'.code.toByte() && header[1] == 'E'.code.toByte() && 
                        header[2] == 'S'.code.toByte() && header[3] == 0x1A.toByte()) {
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
                        return digest.digest().joinToString("") { "%02x".format(it) }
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
            return digest.digest().joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {}
        return ""
    }
}
