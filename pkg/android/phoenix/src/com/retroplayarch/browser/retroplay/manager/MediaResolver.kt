package com.retroplayarch.browser.retroplay.manager

import android.content.Context
import android.os.Environment
import android.util.Log
import com.retroplayarch.browser.retroplay.GameItem
import com.retroplayarch.browser.retroplay.db.GameEntity
import com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils
import com.retroplayarch.browser.retroplay.metadata.ThumbnailDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * MediaResolver - Centralizes logic for finding thumbnails, logos, and screenshots on disk.
 * Extracted from GameDataManager (Phase 1 Refactor).
 */
object MediaResolver {

    private const val ASSET_FALLBACK = "file:///android_asset/img/fallback.png"
    private var cachedThumbnailsDir: String? = null

    /**
     * Resolves the primary thumbnails directory based on config or common fallbacks.
     */
    fun getThumbnailsDirectory(context: Context): String {
        cachedThumbnailsDir?.let { return it }
        
        var path = ""
        // 1. Try Config Location (Simplified for refactor - assuming helper is available)
        try {
            val configDirRaw = com.retroplayarch.browser.preferences.util.UserPreferences.getDefaultConfigPath(context)
            if (configDirRaw != null) {
                val configFile = com.retroplayarch.browser.preferences.util.ConfigFile(configDirRaw)
                val thumbnailsDir = configFile.getString("thumbnails_directory")
                if (!thumbnailsDir.isNullOrEmpty() && thumbnailsDir != "default") {
                    path = thumbnailsDir.replace("~", Environment.getExternalStorageDirectory().absolutePath)
                }
            }
        } catch (e: Exception) {
            Log.e("MediaResolver", "Failed to resolve thumbnails_directory from config", e)
        }

        // 2. Fallbacks
        if (path.isEmpty() || !File(path).exists()) {
            val root = Environment.getExternalStorageDirectory()
            val candidates = listOf(
                File(root, "retroplayarch/thumbnails"),
                File(root, "RetroArch/thumbnails"),
                File(root, "thumbnails")
            )
            val found = candidates.find { it.exists() && it.isDirectory && it.list()?.isNotEmpty() == true }
            path = found?.absolutePath ?: File(root, "retroplayarch/thumbnails").absolutePath
        }

        cachedThumbnailsDir = path
        return path
    }

    /**
     * Heuristic resolution of media paths for a GameItem.
     */
    suspend fun resolveMediaPaths(game: GameItem, thumbnailsDir: String, forceRefresh: Boolean = false): GameItem = withContext(Dispatchers.IO) {
        val isArcade = game.systemCategory.startsWith("ARCADE")
        val resolvedSystem = game.mediaSystemRel ?: ThumbnailDownloader.resolveLibretroSystemName(game.system)

        val sysDirs = mutableListOf<String>()
        if (isArcade) {
            val alternates = if (resolvedSystem == "MAME") listOf("FBNeo - Arcade Games", "Arcade", "FinalBurn Neo")
                             else if (resolvedSystem == "FBNeo - Arcade Games") listOf("MAME", "Arcade", "FinalBurn Neo")
                             else listOf("FBNeo - Arcade Games", "MAME", "Arcade", "FinalBurn Neo")
            sysDirs.add(resolvedSystem)
            sysDirs.addAll(alternates)
        } else {
            sysDirs.add(resolvedSystem)
            if (game.system != resolvedSystem) sysDirs.add(game.system)
        }

        val candidates = generateThumbnailCandidates(game)

        if (!forceRefresh && 
            game.imagePath.isNotEmpty() && File(game.imagePath).exists() &&
            game.imagePath != ASSET_FALLBACK
        ) {
            return@withContext game.copy(
                thumbnailCandidates = candidates,
                screenshotCandidates = candidates,
                titleScreenCandidates = candidates
            )
        }

        val finalBoxart = findBestCandidate(candidates, "Named_Boxarts", sysDirs, thumbnailsDir)
        val finalSnap = findBestCandidate(candidates, "Named_Snaps", sysDirs, thumbnailsDir)
        val finalTitle = findBestCandidate(candidates, "Named_Titles", sysDirs, thumbnailsDir)

        val resolvedBoxart = finalBoxart.ifEmpty { finalSnap }.ifEmpty { finalTitle }.ifEmpty { ASSET_FALLBACK }
        val resolvedSnap = finalSnap.ifEmpty { finalTitle }.ifEmpty { finalBoxart }.ifEmpty { ASSET_FALLBACK }
        val resolvedTitle = finalTitle.ifEmpty { finalBoxart }.ifEmpty { finalSnap }.ifEmpty { ASSET_FALLBACK }

        val winnerBaseName = if (resolvedBoxart != ASSET_FALLBACK) {
            resolvedBoxart.substringAfterLast("/").substringBeforeLast(".")
        } else null

        game.copy(
            imagePath = resolvedBoxart,
            screenshotPath = resolvedSnap,
            titleScreenPath = resolvedTitle,
            thumbnailCandidates = candidates,
            screenshotCandidates = candidates,
            titleScreenCandidates = candidates,
            mediaSystemRel = resolvedSystem,
            mediaBaseName = winnerBaseName
        )
    }

    private fun findBestCandidate(candidates: List<String>, subDir: String, folders: List<String>, thumbnailsDir: String): String {
        val extensions = listOf(".png", ".webp", ".jpg", ".jpeg", ".svg")
        for (system in folders) {
            val subDirPath = File(File(thumbnailsDir, system), subDir)
            if (!subDirPath.exists()) continue
            
            // Exact Match
            for (c in candidates) {
                for (ext in extensions) {
                    val file = File(subDirPath, c + ext)
                    if (file.exists()) return file.absolutePath
                }
            }

            // Prefix Match (Lenient)
            val files = subDirPath.listFiles() ?: continue
            for (file in files) {
                for (c in candidates) {
                    if (isTruePrefix(file.name, c)) return file.absolutePath
                }
            }
        }
        return ""
    }

    fun generateThumbnailCandidates(game: GameItem): List<String> {
        val candidates = mutableListOf<String>()
        game.mediaBaseName?.let { candidates.add(it) }

        val rawRomBaseName = if (game.path.contains("#")) {
            game.path.substringAfterLast("#").substringBeforeLast(".")
        } else {
            game.path.substringAfterLast("/").substringBeforeLast(".")
        }
        candidates.add(rawRomBaseName)
        candidates.add(PhoenixScannerUtils.sanitizeThumbnailName(rawRomBaseName))

        if (game.systemCategory.startsWith("ARCADE")) {
            if (game.label.isNotEmpty()) candidates.add(game.label)
        } else {
            val variants = ThumbnailDownloader.generateNameVariants(game.label, game.system)
            candidates.addAll(variants)
        }
        
        return candidates.distinct().filter { it.isNotEmpty() }
    }

    private fun isTruePrefix(fileName: String, prefix: String): Boolean {
        val nameWithoutExt = fileName.substringBeforeLast(".")
        if (nameWithoutExt.equals(prefix, ignoreCase = true)) return true
        val regex = Regex("^${Regex.escape(prefix)}(?:\\s|_|\\()", RegexOption.IGNORE_CASE)
        return regex.containsMatchIn(nameWithoutExt)
    }
}
