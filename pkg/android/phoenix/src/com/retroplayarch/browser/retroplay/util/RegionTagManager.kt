package com.retroplayarch.browser.retroplay.util

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.InputStreamReader

/**
 * RegionTagManager (PHOENIX V35)
 * 
 * Extracts region information from ROM filenames based on tags_list.json configuration.
 * Avoids capturing non-region tags in parentheses.
 */
object RegionTagManager {
    private const val TAG = "RegionTagManager"
    private var tagsData: TagsData? = null

    data class TagsData(
        val tags_parentheses: TagsParentheses,
        val tags_crochets: TagsCrochets
    )

    data class TagsParentheses(
        val regions_principales: List<String>,
        val regions_abregees: Map<String, String>,
        val langues: Map<String, String>,
        val multi_langues: List<String>,
        val revisions_et_etats: List<String>,
        val systeme: List<String>
    )

    data class TagsCrochets(
        val statut_dump: Map<String, String>,
        val modifications: Map<String, String>
    )

    /**
     * Load tags configuration from assets
     */
    fun ensureLoaded(context: Context) {
        if (tagsData != null) return
        try {
            context.assets.open("database/tags_list.json").use { input ->
                val reader = InputStreamReader(input)
                val type = object : TypeToken<TagsData>() {}.type
                tagsData = Gson().fromJson(reader, type)
                android.util.Log.d(TAG, "Successfully loaded tags_list.json")
            }
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to load database/tags_list.json", e)
        }
    }

    /**
     * Extract regions from filename (e.g., "Game (USA, Europe) (Beta)" -> "USA, Europe")
     */
    fun extractRegions(filename: String): String {
        val data = tagsData ?: return ""
        val regionsFound = mutableSetOf<String>()
        
        // Find all content within parentheses: (tag)
        val parenRegex = Regex("\\(([^\\)]+)\\)")
        val matches = parenRegex.findAll(filename)
        
        for (match in matches) {
            val tagContent = match.groupValues[1] // e.g., USA or USA, Europe
            
            // PHOENIX V36: Handle comma-separated tags within parentheses
            val subTags = tagContent.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            
            for (subTag in subTags) {
                val tagWithParens = "($subTag)"
                
                // 1. Check regions_principales
                if (data.tags_parentheses.regions_principales.contains(tagWithParens)) {
                    regionsFound.add(subTag)
                    continue
                }
                
                // 2. Check regions_abregees
                data.tags_parentheses.regions_abregees[tagWithParens]?.let { resolved ->
                    resolved.split(",").forEach { 
                        val trimmed = it.trim()
                        if (trimmed.isNotEmpty()) regionsFound.add(trimmed)
                    }
                }
            }
        }
        
        return if (regionsFound.isEmpty()) "" else regionsFound.sorted().joinToString(", ")
    }

    /**
     * Optional: Extract all regions from filename including fallback regex if not in JSON
     * Not used for now as per user request to use unique tags to avoid non-region tags.
     */
}
