package com.retroplayarch.browser.retroplay.metadata

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.NodeList

object GamelistParser {

    // Cache: ParentDir Path -> (ROM Name -> Metadata)
    private val cache = ConcurrentHashMap<String, Map<String, GameMetadata>>()

    fun findAndParseGamelist(context: android.content.Context, romFile: File, systemName: String = ""): GameMetadata? {
        val parentDir = romFile.parentFile ?: return null
        val parentPath = parentDir.absolutePath
        
        // 1. Check Local Cache (ROM Folder)
        val localDirCache = cache[parentPath] ?: loadDirectoryMetadata(parentDir)
        localDirCache[romFile.name]?.let { return it }

        // 2. Check Global Metadata (Internal Storage)
        if (systemName.isNotEmpty()) {
            val globalPath = "${context.filesDir.absolutePath}/database/metadata/$systemName"
            val globalDirCache = cache[globalPath] ?: loadDirectoryMetadata(File(globalPath))
            globalDirCache[romFile.name]?.let { return it }
            
            // 3. Check Global Metadata (Assets)
            // Note: Parallel assets reading is tricky, but let's check one specific path if needed.
            // For now, internal storage and local next to ROM cover most cases.
        }
        
        return null
    }

    private fun loadDirectoryMetadata(parentDir: File): Map<String, GameMetadata> {
        val metadataMap = mutableMapOf<String, GameMetadata>()
        val gamelistFile = File(parentDir, "gamelist.xml")

        if (!gamelistFile.exists()) {
            cache[parentDir.absolutePath] = metadataMap
            return metadataMap
        }

        try {
            val dbFactory = DocumentBuilderFactory.newInstance()
            val dBuilder = dbFactory.newDocumentBuilder()
            val doc = dBuilder.parse(gamelistFile)
            doc.documentElement.normalize()

            val gameNodes: NodeList = doc.getElementsByTagName("game")
            for (i in 0 until gameNodes.length) {
                val gameNode = gameNodes.item(i) as Element
                val path = getTagValue("path", gameNode)?.trim() ?: ""
                
                if (path.isNotEmpty()) {
                    var fileName = File(path).name
                    if (fileName.contains("#")) {
                        fileName = fileName.substringBefore("#")
                    }
                    metadataMap[fileName] = parseGameNode(gameNode)
                }
            }
            
            cache[parentDir.absolutePath] = metadataMap
            return metadataMap

        } catch (e: Exception) {
            e.printStackTrace()
        }
        
        return emptyMap()
    }

    private fun parseGameNode(element: Element): GameMetadata {
        return GameMetadata(
            name = getTagValue("name", element) ?: "",
            description = getTagValue("desc", element) ?: "",
            developer = getTagValue("developer", element) ?: "",
            publisher = getTagValue("publisher", element) ?: "",
            genre = getTagValue("genre", element) ?: "",
            releaseDate = parseDate(getTagValue("releasedate", element)),
            rating = parseRating(getTagValue("rating", element)),
            players = getTagValue("players", element) ?: "",
            isBios = getTagValue("isbios", element)?.lowercase() == "true" || getTagValue("isbios", element) == "yes",
            isRunnable = getTagValue("runnable", element)?.lowercase() != "false" && getTagValue("runable", element)?.lowercase() != "false"
        )
    }

    private fun getTagValue(tag: String, element: Element): String? {
        val nodeList = element.getElementsByTagName(tag)
        if (nodeList != null && nodeList.length > 0) {
            val node = nodeList.item(0)
            if (node.hasChildNodes()) {
                 // Iterate to find text content, ignoring comments etc
                 // usually firstChild is valid for simple tags
                 return node.textContent // textContent is safer than firstChild.nodeValue
            }
        }
        return null
    }

    private fun parseDate(dateStr: String?): String {
        if (dateStr.isNullOrEmpty()) return ""
        // ES Date Format: YYYYMMDDT000000 or YYYYMMDD
        // We want YYYY or YYYY-MM
        try {
            if (dateStr.length >= 8 && dateStr.contains("T")) {
                return dateStr.substring(0, 4) // Return Year
            }
            if (dateStr.length >= 4) {
                 return dateStr.substring(0, 4)
            }
        } catch (e: Exception) {}
        return dateStr
    }
    
    private fun parseRating(ratingStr: String?): Float {
         if (ratingStr.isNullOrEmpty()) return 0f
         // ES Rating is 0.0 to 1.0 (e.g. 0.75)
         try {
             return ratingStr.toFloat()
         } catch (e: Exception) {
             return 0f
         }
    }
}
