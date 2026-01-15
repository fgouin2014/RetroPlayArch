package com.retroplayarch.browser.retroplay.metadata

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.NodeList

object GamelistParser {

    fun findAndParseGamelist(romFile: File): GameMetadata? {
        try {
            // 1. Look for gamelist.xml in the same folder
            val parentDir = romFile.parentFile ?: return null
            val gamelistFile = File(parentDir, "gamelist.xml")

            if (!gamelistFile.exists()) return null

            // 2. Parse XML
            val dbFactory = DocumentBuilderFactory.newInstance()
            val dBuilder = dbFactory.newDocumentBuilder()
            val doc = dBuilder.parse(gamelistFile)
            doc.documentElement.normalize()

            // 3. Find the <game> node that matches our ROM
            val gameNodes: NodeList = doc.getElementsByTagName("game")
            val romName = romFile.name

            for (i in 0 until gameNodes.length) {
                val gameNode = gameNodes.item(i) as Element
                
                // EmulationStation paths often use "./game.zip" or absolute paths.
                // We check if the XML path ends with our ROM name.
                val path = getTagValue("path", gameNode)?.trim() ?: ""
                
                // Normalization check: 
                // XML Path: "./mario.zip" -> EndsWith "mario.zip"
                // XML Path: "C:\Roms\mario.zip" -> EndsWith "mario.zip"
                // This is a loose match but highly effective.
                if (path.isNotEmpty() && path.endsWith(romName, ignoreCase = true)) {
                    return parseGameNode(gameNode)
                }
                
                // Optional: Fallback check by Name (risky if duplicates exist, but helpful if path is weird)
                // val name = getTagValue("name", gameNode)
                // if (name == romFile.nameWithoutExtension) ...
            }

        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    private fun parseGameNode(element: Element): GameMetadata {
        return GameMetadata(
            description = getTagValue("desc", element) ?: "",
            developer = getTagValue("developer", element) ?: "",
            publisher = getTagValue("publisher", element) ?: "",
            genre = getTagValue("genre", element) ?: "",
            releaseDate = parseDate(getTagValue("releasedate", element)),
            rating = parseRating(getTagValue("rating", element)),
            players = getTagValue("players", element) ?: ""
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
            if (dateStr.length >= 4) {
                return dateStr.substring(0, 4) // Return Year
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
