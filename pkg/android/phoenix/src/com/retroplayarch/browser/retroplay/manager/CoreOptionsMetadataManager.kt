package com.retroplayarch.browser.retroplay.manager

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object CoreOptionsMetadataManager {

    private const val METADATA_DIR = "metadata/core_options"
    private const val GITHUB_RAW_BASE = "https://raw.githubusercontent.com/"

    // Mapping derived from libretro-super / official core repos
    private val CORE_REPO_MAPPING = mapOf(
        "snes9x" to "libretro/snes9x/master/libretro/libretro_core_options.h",
        "genesis_plus_gx" to "libretro/Genesis-Plus-GX/master/libretro/libretro_core_options.h",
        "fbneo" to "libretro/FBNeo/master/src/burner/libretro/libretro_core_options.h",
        "mgba" to "mgba-emu/mgba/master/src/platform/libretro/libretro_core_options.h",
        "fceumm" to "libretro/libretro-fceumm/master/libretro_core_options.h",
        "mame2003_plus" to "libretro/mame2003-plus-libretro/master/libretro_core_options.h",
        "stella2014" to "libretro/stella2014-libretro/master/libretro_core_options.h",
        "gambatte" to "libretro/gambatte-libretro/master/libretro/libretro_core_options.h"
    )

    fun getMetadataFile(context: Context, coreId: String): File {
        val dir = File(context.filesDir, METADATA_DIR)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$coreId.json")
    }

    suspend fun fetchMetadataForCore(context: Context, coreId: String): Boolean = withContext(Dispatchers.IO) {
        val repoPath = CORE_REPO_MAPPING[coreId] ?: return@withContext false
        val url = "$GITHUB_RAW_BASE$repoPath"
        
        try {
            // PHOENIX: Fetch and parse purely to internal storage
            val content = URL(url).readText()
            val metadata = parseCoreOptionsHeader(content)
            if (metadata.length() > 0) {
                getMetadataFile(context, coreId).writeText(metadata.toString(2))
                return@withContext true
            }
        } catch (e: Exception) {
            android.util.Log.e("PhoenixMetadata", "Failed to fetch metadata for $coreId", e)
        }
        false
    }

    /**
     * Parses libretro_core_options.h content (v2 format).
     * Extracts keys, labels, descriptions, and valid values.
     */
    fun parseCoreOptionsHeader(content: String): JSONObject {
        val result = JSONObject()
        
        // Regex to match the core option definition structure
        // Pattern: { "key", "label", "info", { { "val1", "label1" }, ... } }
        val optionRegex = Regex(
            """\{\s*"(?<key>[^"]+)"\s*,\s*"(?<label>[^"]+)"\s*,\s*"(?<info>[^"]+)"\s*,\s*\{(?<values>[^\}]+)\}""",
            RegexOption.MULTILINE
        )

        val valueRegex = Regex("""\{\s*"(?<val>[^"]+)"\s*,\s*"(?<valLabel>[^"]+)"\s*\}""")

        optionRegex.findAll(content).forEach { match ->
            val key = match.groups["key"]?.value ?: return@forEach
            val label = match.groups["label"]?.value ?: ""
            val info = match.groups["info"]?.value ?: ""
            val valuesRaw = match.groups["values"]?.value ?: ""

            val valuesList = mutableListOf<String>()
            valueRegex.findAll(valuesRaw).forEach { vMatch ->
                valuesList.add(vMatch.groups["val"]?.value ?: "")
            }

            val entry = JSONObject().apply {
                put("label", label)
                put("info", info)
                put("values", org.json.JSONArray(valuesList))
            }
            result.put(key, entry)
        }

        return result
    }
}
