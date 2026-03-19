package com.retroplayarch.browser.retroplay.metadata

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.retroplayarch.browser.retroplay.ThumbnailDownloader
import com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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
    
    // Configuration for selecting specific columns to scrape (PHOENIX NEW)
    data class ScraperConfig(
        val scrapeSynopsis: Boolean = true,
        val scrapeDeveloper: Boolean = true,
        val scrapePublisher: Boolean = true,
        val scrapeGenre: Boolean = true,
        val scrapeDate: Boolean = true,
        val scrapePlayers: Boolean = true,
        val scrapeSystem: Boolean = true
    )
    
    var currentConfig = ScraperConfig()

    private const val SOFTNAME = "Phoenix"
    
    // User Credentials (ScreenScraper Developer Account)
    private const val USER_ID = "reaper13"
    private const val USER_PASS = "R3BTP2ophOl"
    
    // ScreenScraper limit for non-member/free accounts: 1 thread
    private val apiSemaphore = Semaphore(1)
    
    // Refined System ID Mapping (myplan_27-02-25.md)
    private val SYSTEM_MAPPING = mapOf(
        "Nintendo - Nintendo Entertainment System" to "3",
        "Nintendo - Super Nintendo Entertainment System" to "4",
        "Nintendo - Game Boy" to "9",
        "Nintendo - Game Boy Color" to "10",
        "Nintendo - Game Boy Advance" to "12",
        "Nintendo - Nintendo 64" to "14",
        "Nintendo - Nintendo DS" to "15",
        "Sega - Master System - Mark III" to "2",
        "Sega - Mega Drive - Genesis" to "1",
        "Sega - Game Gear" to "21",
        "Sega - Saturn" to "22",
        "Sega - Dreamcast" to "23",
        "Sony - PlayStation" to "57",
        "Sony - PlayStation 2" to "58",
        "Sony - PlayStation Portable" to "61",
        "Atari - 2600" to "26",
        "Atari - 7800" to "27",
        "Atari - Lynx" to "28",
        "SNK - Neo Geo" to "142",
        "MAME" to "75",
        "FBNeo - Arcade Games" to "75" // FBNeo often uses MAME IDs or specific ones, 75 is safe for general arcade
    )

    private val gson = Gson()

    /**
     * Search for a game using MD5 (Priority) or Name
     */
    suspend fun getMetadata(
        romPath: String,
        romLabel: String,
        crc: String = "",
        md5: String = "",
        systemName: String = ""
    ): Map<String, String>? = withContext(Dispatchers.IO) {
        
        val resolvedSystemId = SYSTEM_MAPPING[systemName] 
            ?: SYSTEM_MAPPING[ThumbnailDownloader.resolveLibretroSystemName(systemName)]
            ?: ""
            
        // PHOENIX: Correct Arcade detection (NeoGeo=142, MAME=75, FBNeo=213)
        val isArcade = resolvedSystemId == "142" || resolvedSystemId == "75" || resolvedSystemId == "213"
        val gameLogName = romLabel.ifEmpty { File(romPath).name }
        val startTotal = System.currentTimeMillis()

        // PHOENIX: Payload Optimization (Try jeuRecherche first if we have a full title)
        // jeuRecherche is MUCH lighter (no 'roms' block) but only works with recherche= (title)
        val hasFullTitle = romLabel.contains(" ") || romLabel.length > 8
        if (hasFullTitle) {
            Log.d(TAG, "[$gameLogName] ScreenScraper: Trying LIGHT search (jeuRecherche) for title: $romLabel")
            val lightResult = queryApi("jeuRecherche.php", "recherche=${URLEncoder.encode(romLabel, "UTF-8")}&systemeid=$resolvedSystemId")
            if (lightResult != null) {
                Log.i(TAG, "[$gameLogName] ScreenScraper Matched (LIGHT) in ${System.currentTimeMillis() - startTotal}ms")
                return@withContext lightResult
            }
        }

        // Priority 1: Arcade Fast Path (Search by Filename) - Requires jeuInfos.php
        if (isArcade) {
            val romFileName = File(romPath).nameWithoutExtension
            Log.i(TAG, "[$gameLogName] ScreenScraper Arcade: Fast Path (HEAVY) by romnom=$romFileName (SysId=$resolvedSystemId)")
            val result = queryApi("jeuInfos.php", "romnom=${URLEncoder.encode(romFileName, "UTF-8")}&systemeid=$resolvedSystemId")
            if (result != null) {
                Log.d(TAG, "[$gameLogName] ScreenScraper Matched (HEAVY) in ${System.currentTimeMillis() - startTotal}ms")
                return@withContext result
            }
        }

        // Priority 2: Search by MD5 (Consoles)
        if (!isArcade && md5.isNotEmpty()) {
            Log.i(TAG, "[$gameLogName] Searching ScreenScraper by MD5: $md5")
            val result = queryApi("jeuInfos.php", "md5=$md5&systemeid=$resolvedSystemId")
            if (result != null) return@withContext result
        }

        // Priority 3: Search by CRC (Consoles)
        if (!isArcade && crc.isNotEmpty() && crc != "DETECT" && crc != "00000000") {
            Log.i(TAG, "[$gameLogName] Searching ScreenScraper by CRC: $crc")
            val result = queryApi("jeuInfos.php", "crc=$crc&systemeid=$resolvedSystemId")
            if (result != null) return@withContext result
        }

        // Priority 4: Search by Name Fallback (HEAVY)
        val cleanName = PhoenixScannerUtils.cleanForSearch(romLabel)
        Log.i(TAG, "[$gameLogName] Searching ScreenScraper by Name (HEAVY): $cleanName (SysId=$resolvedSystemId)")
        val result = queryApi("jeuInfos.php", "romnom=${URLEncoder.encode(cleanName, "UTF-8")}&systemeid=$resolvedSystemId")
        
        Log.d(TAG, "[$gameLogName] ScreenScraper finished in ${System.currentTimeMillis() - startTotal}ms (Result: ${result != null})")
        return@withContext result
    }

    private suspend fun queryApiJson(endpoint: String, params: String): String? = apiSemaphore.withPermit {
        val startCall = System.currentTimeMillis()
        val fullUrl = "https://api.screenscraper.fr/api2/$endpoint?devid=$USER_ID&devpassword=$USER_PASS&softname=$SOFTNAME&output=json&romtype=rom&$params"
        
        var connection: HttpURLConnection? = null
        try {
            connection = URL(fullUrl).openConnection() as HttpURLConnection
            connection.connectTimeout = 3000
            connection.readTimeout = 5000 
            connection.requestMethod = "GET"
            
            val responseCode = connection.responseCode
            val duration = System.currentTimeMillis() - startCall
            
            if (responseCode == 429) {
                 Log.e(TAG, "ScreenScraper: 429 Too many requests (${duration}ms)")
                 return null
            }

            if (responseCode == 404 || responseCode == 403) {
                 Log.d(TAG, "ScreenScraper: $responseCode (${duration}ms) for params: $params")
                 return null
            }
            
            val isError = responseCode != HttpURLConnection.HTTP_OK
            val stream = if (isError) connection.errorStream else connection.inputStream
            val responseStr = stream?.bufferedReader()?.use { it.readText() } ?: ""
            
            if (isError) {
                Log.e(TAG, "ScreenScraper: API Error $responseCode: $responseStr")
                return null
            }
            
            Log.d(TAG, "ScreenScraper: Success 200 (${duration}ms) from $endpoint")
            return responseStr
            
        } catch (e: Exception) {
            val duration = System.currentTimeMillis() - startCall
            Log.e(TAG, "ScreenScraper: Failed after ${duration}ms: ${e.message}")
            return null
        } finally {
            connection?.disconnect()
        }
    }

    private suspend fun queryApi(endpoint: String, params: String): Map<String, String>? {
        val json = queryApiJson(endpoint, params)
        return if (json != null) parseResponse(json) else null
    }

    /**
     * Search for games returning multiple candidates (for UI selection)
     */
    suspend fun searchGames(
        query: String,
        systemName: String = ""
    ): List<Map<String, String>> = withContext(Dispatchers.IO) {
        val resolvedSystemId = SYSTEM_MAPPING[systemName] 
            ?: SYSTEM_MAPPING[ThumbnailDownloader.resolveLibretroSystemName(systemName)]
            ?: ""
        
        Log.i(TAG, "ScreenScraper Manual Search: '$query' (System: $systemName)")
        val json = queryApiJson("jeuRecherche.php", "recherche=${URLEncoder.encode(query, "UTF-8")}&systemeid=$resolvedSystemId")
        return@withContext if (json != null) parseMultiResponse(json) else emptyList()
    }

    private fun parseResponse(json: String): Map<String, String>? {
        try {
            val root = gson.fromJson(json, JsonObject::class.java)
            val response = root.getAsJsonObject("response") ?: return null
            
            val jeu = if (response.has("jeu")) {
                response.getAsJsonObject("jeu")
            } else if (response.has("jeux")) {
                val table = response.getAsJsonArray("jeux")
                if (table != null && table.size() > 0) table[0].asJsonObject else null
            } else null

            return if (jeu != null) extractMetadataFromJeu(jeu) else null
        } catch (e: Exception) {
            Log.e(TAG, "ScreenScraper: Parse failed: ${e.message}")
            return null
        }
    }

    private fun parseMultiResponse(json: String): List<Map<String, String>> {
        val results = mutableListOf<Map<String, String>>()
        try {
            val root = gson.fromJson(json, JsonObject::class.java)
            val response = root.getAsJsonObject("response") ?: return emptyList()
            
            val jeux = if (response.has("jeux")) {
                response.getAsJsonArray("jeux")
            } else if (response.has("jeu")) {
                com.google.gson.JsonArray().apply { add(response.getAsJsonObject("jeu")) }
            } else null

            jeux?.forEach { element ->
                extractMetadataFromJeu(element.asJsonObject)?.let { results.add(it) }
            }
        } catch (e: Exception) {
            Log.e(TAG, "ScreenScraper: Multi-parse failed: ${e.message}")
        }
        return results
    }

    private fun extractMetadataFromJeu(jeu: JsonObject): Map<String, String>? {
        try {
            val metadata = mutableMapOf<String, String>()
            
            // 0. ScreenScraper ID (Internal)
            jeu.get("id")?.asString?.let { metadata["ss_id"] = it }

            // 1. Name (Best Match: region 'fr' > 'wor' > 'us' > 'ss' > First)
            val names = jeu.getAsJsonArray("noms")
            if (names != null && names.size() > 0) {
                 var bestName = ""
                 // PHOENIX: Priority: US/SS/WOR (English) > Original > FR
                 for (n in names) {
                     val obj = n.asJsonObject
                     val region = obj.get("region")?.asString ?: ""
                     if (region == "us" || region == "ss" || region == "wor") {
                         bestName = obj.get("text")?.asString ?: ""
                         break
                     }
                 }
                 if (bestName.isEmpty()) {
                     for (n in names) {
                         val obj = n.asJsonObject
                         if (obj.get("region")?.asString == "ss") {
                             bestName = obj.get("text")?.asString ?: ""
                             break
                         }
                     }
                 }
                 if (bestName.isEmpty()) {
                     for (n in names) {
                         val obj = n.asJsonObject
                         if (obj.get("region")?.asString == "fr") {
                             bestName = obj.get("text")?.asString ?: ""
                             break
                         }
                     }
                 }
                 if (bestName.isEmpty()) bestName = names[0].asJsonObject.get("text")?.asString ?: ""
                 metadata["name"] = bestName
            }
            
            // 2. Synopsis (Description: FR > EN)
            val syns = jeu.getAsJsonArray("synopsis")
            if (syns != null) {
                var bestDesc = ""
                for (s in syns) {
                    val obj = s.asJsonObject
                    if (obj.get("langue")?.asString == "fr") {
                        bestDesc = obj.get("text")?.asString ?: ""
                        break
                    }
                }
                if (bestDesc.isEmpty()) {
                    for (s in syns) {
                        val obj = s.asJsonObject
                        if (obj.get("langue")?.asString == "en") {
                            bestDesc = obj.get("text")?.asString ?: ""
                            break
                        }
                    }
                }
                metadata["description"] = bestDesc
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
                     var bestGenre = ""
                     for (g in genres) {
                         val obj = g.asJsonObject
                         val gNames = obj.getAsJsonArray("noms")
                         if (gNames != null) {
                             for (gn in gNames) {
                                 if (gn.asJsonObject.get("langue")?.asString == "fr") {
                                     bestGenre = gn.asJsonObject.get("text")?.asString ?: ""
                                     break
                                 }
                             }
                         }
                         if (bestGenre.isNotEmpty()) break
                     }
                     if (bestGenre.isEmpty()) {
                         val firstGenreObj = genres[0].asJsonObject
                         val firstGNames = firstGenreObj.getAsJsonArray("noms")
                         if (firstGNames != null) {
                             for (gn in firstGNames) {
                                 if (gn.asJsonObject.get("langue")?.asString == "en") {
                                     bestGenre = gn.asJsonObject.get("text")?.asString ?: ""
                                     break
                                 }
                             }
                         }
                     }
                     metadata["genre"] = bestGenre
                 }
            }
            
            jeu.get("editeur")?.asJsonObject?.get("text")?.asString?.let { metadata["publisher"] = it }
            jeu.get("developpeur")?.asJsonObject?.get("text")?.asString?.let { metadata["developer"] = it }

            // 4. System / Console Extraction (PHOENIX FIXED)
            jeu.get("systeme")?.asJsonObject?.get("noms")?.asJsonArray?.let { sysNames ->
                if (sysNames.size() > 0) {
                    var bestSys = ""
                    for (sn in sysNames) {
                        if (sn.asJsonObject.get("langue")?.asString == "fr") {
                            bestSys = sn.asJsonObject.get("text")?.asString ?: ""
                            break
                        }
                    }
                    if (bestSys.isEmpty()) bestSys = sysNames[0].asJsonObject.get("text")?.asString ?: ""
                    metadata["system"] = bestSys
                }
            }
            
            jeu.get("joueurs")?.apply {
                if (isJsonObject) {
                    asJsonObject.get("text")?.asString?.let { metadata["players"] = it }
                } else if (isJsonPrimitive) {
                    asString.let { metadata["players"] = it }
                }
            }
            
            // PHOENIX: Filter metadata based on configuration
            val config = currentConfig
            val filteredMetadata = mutableMapOf<String, String>()
            
            metadata["name"]?.let { filteredMetadata["name"] = it }
            if (config.scrapeSynopsis) {
                (metadata["description"] ?: metadata["synopsis"])?.let { 
                    filteredMetadata["description"] = com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils.cleanSynopsis(it)
                }
            }
            if (config.scrapeDeveloper) metadata["developer"]?.let { filteredMetadata["developer"] = it }
            if (config.scrapePublisher) metadata["publisher"]?.let { filteredMetadata["publisher"] = it }
            if (config.scrapeGenre) metadata["genre"]?.let { filteredMetadata["genre"] = it }
            if (config.scrapeDate) metadata["releaseDate"]?.let { filteredMetadata["releaseDate"] = it }
            if (config.scrapePlayers) metadata["players"]?.let { filteredMetadata["players"] = it }
            if (config.scrapeSystem) metadata["system"]?.let { filteredMetadata["system"] = it }
            
            // Internal IDs are always kept
            metadata["ss_id"]?.let { filteredMetadata["ss_id"] = it }

            return if (filteredMetadata.isNotEmpty()) filteredMetadata else null
            
        } catch (e: Exception) {
            Log.e(TAG, "ScreenScraper: extract failed: ${e.message}")
            return null
        }
    }
}
