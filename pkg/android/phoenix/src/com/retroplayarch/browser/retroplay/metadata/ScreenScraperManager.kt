package com.retroplayarch.browser.retroplay.metadata

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.retroplayarch.browser.retroplay.ThumbnailDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * ScreenScraper API Manager
 * Unified Live Metadata Source using ScreenScraper.fr API v2
 */
object ScreenScraperManager {
    private const val TAG = "ScreenScraperManager"
    private const val BASE_URL = "https://www.screenscraper.fr/api2/jeuInfos.php"
    private const val SOFTNAME = "Phoenix"
    
    // User Credentials (ScreenScraper Developer Account)
    private const val USER_ID = "reaper13"
    private const val USER_PASS = "R3BTP2ophOl"
    
    // Refined System ID Mapping (myplan_27-02-25.md)
    private val SYSTEM_MAPPING = mapOf(
        "Nintendo - Nintendo Entertainment System" to "2",
        "Nintendo - Super Nintendo Entertainment System" to "1",
        "Nintendo - Game Boy" to "18",
        "Nintendo - Game Boy Color" to "10",
        "Nintendo - Game Boy Advance" to "12",
        "Nintendo - Nintendo 64" to "23",
        "Nintendo - Nintendo DS" to "15",
        "Sega - Master System - Mark III" to "2",
        "Sega - Mega Drive - Genesis" to "4",
        "Sega - Game Gear" to "21",
        "Sega - Saturn" to "18",
        "Sega - Dreamcast" to "23",
        "Sony - PlayStation" to "21",
        "Sony - PlayStation 2" to "146",
        "Sony - PlayStation Portable" to "160",
        "Atari - 2600" to "26",
        "Atari - 7800" to "27",
        "Atari - Lynx" to "28",
        "SNK - Neo Geo" to "142",
        "MAME" to "142",
        "FBNeo - Arcade Games" to "142"
    )

    private val gson = Gson()

    /**
     * Search for a game using MD5 (Priority) or Name
     */
    suspend fun getMetadata(
        context: Context,
        romPath: String,
        romLabel: String,
        crc: String = "",
        md5: String = "",
        systemName: String = ""
    ): Map<String, String>? = withContext(Dispatchers.IO) {
        
        val resolvedSystemId = SYSTEM_MAPPING[systemName] 
            ?: SYSTEM_MAPPING[ThumbnailDownloader.resolveLibretroSystemName(systemName)]
            ?: ""
            
        // Priority 1: Search by MD5 (The Perseverance way)
        if (md5.isNotEmpty()) {
            Log.i(TAG, "Searching ScreenScraper by MD5: $md5 (System: $systemName)")
            val result = queryApi("md5=$md5&systemeid=$resolvedSystemId")
            if (result != null) return@withContext result
        }

        // Priority 2: Search by CRC
        if (crc.isNotEmpty() && crc != "DETECT" && crc != "00000000") {
            Log.i(TAG, "Searching ScreenScraper by CRC: $crc")
            val result = queryApi("crc=$crc&systemeid=$resolvedSystemId")
            if (result != null) return@withContext result
        }

        // Priority 3: Search by Name (last resort)
        val cleanName = romLabel.substringBefore("(").trim()
        val result = queryApi("romnom=${URLEncoder.encode(cleanName, "UTF-8")}&systemeid=$resolvedSystemId")
        
        return@withContext result
    }

    private fun queryApi(params: String): Map<String, String>? {
        val fullUrl = "$BASE_URL?devid=$USER_ID&devpassword=$USER_PASS&softname=$SOFTNAME&output=json&$params"
        
        var connection: HttpURLConnection? = null
        try {
            connection = URL(fullUrl).openConnection() as HttpURLConnection
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            connection.requestMethod = "GET"
            
            // X-Rate-Limit Monitoring (Phase 118.4)
            val remaining = connection.getHeaderField("X-Rate-Limit-Remaining")
            if (remaining != null && remaining == "0") {
                Log.e(TAG, "ScreenScraper: Quota exhausted. Reset at: ${connection.getHeaderField("X-Rate-Limit-Reset")}")
                return null
            }
            
            val responseCode = connection.responseCode
            if (responseCode == 404 || responseCode == 403) {
                 Log.d(TAG, "ScreenScraper: No match or Forbidden ($responseCode) for params: $params")
                 return null
            }
            
            if (responseCode != HttpURLConnection.HTTP_OK) {
                Log.e(TAG, "ScreenScraper: API Error $responseCode: ${connection.responseMessage}")
                return null
            }
            
            val jsonStr = connection.inputStream.bufferedReader().use { it.readText() }
            return parseResponse(jsonStr)
            
        } catch (e: Exception) {
            Log.e(TAG, "ScreenScraper: Connection failed: ${e.message}")
            return null
        } finally {
            connection?.disconnect()
        }
    }

    private fun parseResponse(json: String): Map<String, String>? {
        try {
            val root = gson.fromJson(json, JsonObject::class.java)
            val response = root.getAsJsonObject("response") ?: return null
            val jeu = response.getAsJsonObject("jeu") ?: return null
            
            val metadata = mutableMapOf<String, String>()
            
            // 1. Name (Best Match: FR > EN > First)
            val names = jeu.getAsJsonArray("noms")
            if (names != null && names.size() > 0) {
                 var bestName = ""
                 // Priority 1: FR
                 for (n in names) {
                     val obj = n.asJsonObject
                     if (obj.get("langue")?.asString == "fr") {
                         bestName = obj.get("nom")?.asString ?: ""
                         break
                     }
                 }
                 // Priority 2: EN
                 if (bestName.isEmpty()) {
                     for (n in names) {
                         val obj = n.asJsonObject
                         val lang = obj.get("langue")?.asString ?: ""
                         if (lang == "en" || lang == "us") {
                             bestName = obj.get("nom")?.asString ?: ""
                             break
                         }
                     }
                 }
                 // Priority 3: First
                 if (bestName.isEmpty()) bestName = names[0].asJsonObject.get("nom")?.asString ?: ""
                 
                 metadata["name"] = bestName
            }
            
            // 2. Metadata (Description: FR > EN)
            jeu.getAsJsonObject("metadonnees")?.let { meta ->
                meta.getAsJsonArray("synopsis")?.let { syns ->
                    var bestDesc = ""
                    for (s in syns) {
                        val obj = s.asJsonObject
                        if (obj.get("langue")?.asString == "fr") {
                            bestDesc = obj.get("texte")?.asString ?: ""
                            break
                        }
                    }
                    if (bestDesc.isEmpty()) {
                        for (s in syns) {
                            val obj = s.asJsonObject
                            if (obj.get("langue")?.asString == "en") {
                                bestDesc = obj.get("texte")?.asString ?: ""
                                break
                            }
                        }
                    }
                    metadata["description"] = bestDesc
                }
            }
            
            // 3. Info (Date, Genre, Players)
            jeu.get("dates")?.asJsonArray?.let { dates ->
                 if (dates.size() > 0) {
                     val d = dates[0].asJsonObject.get("text")?.asString ?: ""
                     if (d.length >= 4) metadata["releaseDate"] = d.take(4)
                 }
            }
            
            jeu.get("genres")?.asJsonArray?.let { genres ->
                 if (genres.size() > 0) {
                     // Try to find FR genre
                     var bestGenre = ""
                     for (g in genres) {
                         val obj = g.asJsonObject
                         val gNames = obj.getAsJsonArray("noms")
                         for (gn in gNames) {
                             if (gn.asJsonObject.get("langue")?.asString == "fr") {
                                 bestGenre = gn.asJsonObject.get("nom")?.asString ?: ""
                                 break
                             }
                         }
                         if (bestGenre.isNotEmpty()) break
                     }
                     metadata["genre"] = bestGenre
                 }
            }
            
            jeu.get("editeur")?.asJsonObject?.get("nom")?.asString?.let { metadata["publisher"] = it }
            jeu.get("developpeur")?.asJsonObject?.get("nom")?.asString?.let { metadata["developer"] = it }
            jeu.get("joueurs")?.asString?.let { metadata["players"] = it }
            
            return if (metadata.isNotEmpty()) metadata else null
            
        } catch (e: Exception) {
            Log.e(TAG, "ScreenScraper: Parse failed: ${e.message}")
            return null
        }
    }
}
