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
     * Convert a local file path to a safe Coil model object.
     * PHOENIX V48: Returns a clean File object to avoid HWUI 'unimplemented' crashes.
     * Refreshing must be handled via memoryCacheKey/diskCacheKey in the ImageRequest.
     */
    fun toCoilModel(path: String): Any {
        if (path.isEmpty()) return ""
        
        // PHOENIX: Support for internal assets and explicit file URIs
        if (path.startsWith("file:///android_asset/")) {
            return android.net.Uri.parse(path)
        }
        
        if (path.startsWith("file://")) {
            return android.net.Uri.parse(path)
        }

        if (!path.startsWith("/")) return path

        val file = File(path)
        if (!file.exists()) return ""

        return file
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

        // PHOENIX V49: Keep '&' for API search (Pure)
        
        // PHOENIX: Modern Normalization (Accents)
        val utils = com.retroplayarch.browser.retroplay.util.RomanNumeralUtils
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
                        
                        // PHOENIX: Skip NES/SNES header for RDB parity (Consistent with CRC logic)
                        if (entry.name.endsWith(".nes", ignoreCase = true)) {
                            val header = ByteArray(16)
                            val headerRead = zis.read(header)
                            if (headerRead == 16 && header[0].toInt().toChar() == 'N' && header[1].toInt().toChar() == 'E' && 
                                header[2].toInt().toChar() == 'S' && header[3] == 0x1A.toByte()) {
                                // Header skipped
                            } else if (headerRead > 0) {
                                digest.update(header, 0, headerRead)
                            }
                        } else if (entry.name.endsWith(".smc", ignoreCase = true)) {
                            // SNES Copier Header: 512 bytes
                            if (entry.size != -1L && entry.size % 1024 == 512L) {
                                val dummy = ByteArray(512)
                                zis.read(dummy)
                            }
                        }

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
                // PHOENIX: Skip NES/SNES header for RDB parity
                if (file.extension.lowercase() == "nes") {
                    val header = ByteArray(16)
                    val read = input.read(header)
                    if (read == 16 && header[0].toInt().toChar() == 'N' && header[1].toInt().toChar() == 'E' && 
                        header[2].toInt().toChar() == 'S' && header[3] == 0x1A.toByte()) {
                        // Header skipped
                    } else if (read > 0) {
                        digest.update(header, 0, read)
                    }
                } else if (file.extension.lowercase() == "smc") {
                    if (file.length() % 1024 == 512L) {
                        val dummy = ByteArray(512)
                        input.read(dummy)
                    }
                }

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
     * PHOENIX: Centralized ROM extension check.
     */
    fun isRomFile(file: File): Boolean {
        val name = file.name.lowercase()
        // PHOENIX: Explicitly exclude common metadata/config files
        if (name == "console.json" || name == "readme.txt" || name == "playlist.lpl") return false
        if (name.startsWith(".") || name.startsWith("metadata")) return false

        val validExtensions = setOf(
            "nes", "fds", "unf", "unif", "smc", "sfc", "swc", "fig", "gb", "gbc", "gba", "n64", "z64", "v64",
            "nds", "rvz", "iso", "wua", "3ds", "cia", "sms", "gg", "md", "gen", "smd", "bin", "32x", "cd", 
            "cue", "chd", "pbp", "a26", "a52", "a78", "lnx", "jag", "pce", "sgx", "ngp", "ngc", "ws", "wsc", 
            "zip", "7z", "pak", "tap", "tzx", "d64", "prg", "t64", "adf", "vhd", "img", "lha", "cdi", "gdi", 
            "cso", "vb", "m3u"
        )
        return file.extension.lowercase() in validExtensions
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
    fun getThumbnailBaseName(path: String): String {
        val fullFilename = if (path.contains("#")) {
            path.substringAfterLast("#")
        } else {
            path.substringAfterLast("/")
        }
        val baseFromPath = if (fullFilename.contains(".")) {
            fullFilename.substringBeforeLast(".")
        } else {
            fullFilename
        }
        return sanitizeThumbnailName(baseFromPath)
    }

    /**
     * PHOENIX: Centralized year extraction from any date string format.
     * Handles: "YYYY-MM-DD" (ScreenScraper ISO), "Mon DD, YYYY" (OpenVGDB), plain "YYYY", etc.
     * Extracts the first 4-digit sequence found in the string.
     */
    fun extractYear(dateStr: String?): Int {
        if (dateStr.isNullOrEmpty()) return 0
        return Regex("\\d{4}").find(dateStr)?.value?.toIntOrNull() ?: 0
    }

    /**
     * Convenience overload for nullable Map values — tries multiple keys in order.
     */
    fun extractYear(candidate: Map<String, Any?>, vararg keys: String): Int {
        for (key in keys) {
            val year = extractYear(candidate[key]?.toString())
            if (year > 0) return year
        }
        return 0
    }
}

