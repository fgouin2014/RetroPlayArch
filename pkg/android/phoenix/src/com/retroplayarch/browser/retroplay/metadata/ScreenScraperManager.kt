package com.retroplayarch.browser.retroplay.metadata

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.retroplayarch.browser.retroplay.ThumbnailDownloader
import com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * ScreenScraperManager - Gateway to the ScreenScraper.fr API for metadata enrichment.
 */
object ScreenScraperManager {
    private const val TAG = "ScreenScraperManager"
    
    // PHOENIX: Scraper Configuration
    data class ScraperConfig(
        val scrapeSynopsis: Boolean = true,
        val scrapeDeveloper: Boolean = true,
        val scrapePublisher: Boolean = true,
        val scrapeGenre: Boolean = true,
        val scrapePlayers: Boolean = true,
        val scrapeDate: Boolean = true,
        val scrapeSystem: Boolean = true,
        val scrapeRating: Boolean = true,
        val scrapeFranchise: Boolean = true,
        val scrapeArcadeButtons: Boolean = true,
        val scrapeOrientation: Boolean = true
    )
    
    var currentConfig = ScraperConfig()
    
    private const val SOFTNAME = "Phoenix"
    
    // PHOENIX: Secure Credentials (from SharedPreferences or Defaults)
    private fun getCredentials(context: Context): Pair<String, String> {
        val prefs = context.getSharedPreferences("RetroPlayPrefs", Context.MODE_PRIVATE)
        // PHOENIX V18: Restore working REAPER13 as default fallback
        val userId = prefs.getString("ss_user_id", "reaper13") ?: "reaper13"
        val userPass = prefs.getString("ss_user_pass", "R3BTP2ophOl") ?: "R3BTP2ophOl"
        return Pair(userId, userPass)
    }

    private fun isNetworkAvailable(context: Context): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork ?: return false
        val activeNetwork = connectivityManager.getNetworkCapabilities(network) ?: return false
        return when {
            activeNetwork.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> true
            activeNetwork.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> true
            activeNetwork.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> true
            else -> false
        }
    }
    
    // ScreenScraper limit for non-member/free accounts: 1 thread
    private val apiSemaphore = Semaphore(1)

    private val SYSTEM_MAPPING = mapOf(
        "Nintendo - Nintendo Entertainment System" to "3",
        "Nintendo - Super Nintendo Entertainment System" to "4",
        "Nintendo - Nintendo 64" to "14",
        "Nintendo - Game Boy" to "9",
        "Nintendo - Game Boy Color" to "10",
        "Nintendo - Game Boy Advance" to "12",
        "Nintendo - Nintendo DS" to "15",
        "Sega - Mega Drive - Genesis" to "1",
        "Sega - Master System - Mark III" to "2",
        "Sega - Game Gear" to "21",
        "Sony - PlayStation" to "57",
        "Sony - PlayStation Portable" to "61",
        "Atari - 2600" to "26",
        "Atari - 7800" to "27",
        "Atari - Lynx" to "28",
        "SNK - Neo Geo" to "142",
        "Capcom - CP System I" to "164",
        "Capcom - CP System II" to "165",
        "Capcom - CP System III" to "166",
        "Capcom" to "75",
        "Konami" to "75",
        "Taito" to "75",
        "Namco" to "75",
        "Midway" to "75",
        "Data East" to "75",
        "Technos" to "75",
        "Irem" to "75",
        "Arcade" to "75",
        "MAME" to "75",
        "FBNeo - Arcade Games" to "75"
    )

    private fun resolveSystemId(systemName: String): String {
        if (systemName.isEmpty()) return ""
        
        // PHOENIX: Try exact mapping first
        SYSTEM_MAPPING[systemName]?.let { return it }
        
        // PHOENIX: Robust Fallback (GBC, SNES, NES, etc.)
        val lower = systemName.lowercase()
        return when {
            lower.contains("game boy color") || lower == "gbc" -> "10"
            lower.contains("game boy advance") || lower == "gba" -> "12"
            lower.contains("game boy") || lower == "gb" -> "9"
            lower.contains("super nintendo") || lower.contains("snes") || lower == "sfc" -> "4"
            lower.contains("nintendo entertainment") || lower.contains("nes") || lower == "fc" -> "3"
            lower.contains("nintendo 64") || lower == "n64" -> "14"
            lower.contains("nintendo ds") || lower == "nds" -> "15"
            lower.contains("playstation portable") || lower == "psp" -> "61"
            lower.contains("playstation") || lower == "ps1" || lower == "psx" -> "57"
            lower.contains("mega drive") || lower.contains("genesis") || lower == "md" -> "1"
            lower.contains("master system") || lower == "ms" -> "2"
            lower.contains("neo geo") || lower == "neogeo" -> "142"
            lower.contains("arcade") || lower.contains("mame") || lower.contains("fbneo") || lower.contains("capcom") -> "75"
            else -> ""
        }
    }

    private val gson = Gson()

    suspend fun getMetadata(
        context: Context,
        romPath: String,
        romLabel: String = "",
        crc: String = "",
        md5: String = "",
        systemName: String = ""
    ): Map<String, String>? = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable(context)) {
            Log.w(TAG, "ScreenScraper: Network unavailable, skipping.")
            return@withContext null
        }

        val gameLogName = File(romPath).name
        val resolvedSystemId = resolveSystemId(systemName)
            
        val isArcade = resolvedSystemId == "142" || resolvedSystemId == "75" || resolvedSystemId == "213" || resolvedSystemId == "164" || resolvedSystemId == "165" || resolvedSystemId == "166"
        val startTotal = System.currentTimeMillis()

        // PHOENIX: Payload Optimization (Try jeuRecherche first if we have a full title)
        val hasFullTitle = romLabel.contains(" ") || romLabel.length > 8
        if (hasFullTitle) {
            // PHOENIX V22: Clean romLabel for better API matching
            val cleanLabelForSearch = romLabel.replace(Regex("\\(.*?\\)|\\[.*?\\]"), "").trim()
            Log.d(TAG, "[$gameLogName] ScreenScraper: Trying LIGHT search (jeuRecherche) for title: '$cleanLabelForSearch' (was '$romLabel')")
            val lightResult = queryApi(context, "jeuRecherche.php", "recherche=${URLEncoder.encode(cleanLabelForSearch, "UTF-8")}&systemeid=$resolvedSystemId")
            if (lightResult != null) {
                 Log.i(TAG, "[$gameLogName] ScreenScraper Matched (LIGHT) in ${System.currentTimeMillis() - startTotal}ms")
                 return@withContext lightResult
            }
        }

        // Priority 1: Arcade Fast Path (Search by Filename)
        if (isArcade) {
            val romFileName = File(romPath).nameWithoutExtension
            Log.i(TAG, "[$gameLogName] ScreenScraper Arcade: Fast Path by romnom=$romFileName (SysId=$resolvedSystemId)")
            val result = queryApi(context, "jeuInfos.php", "romnom=${URLEncoder.encode(romFileName, "UTF-8")}&systemeid=$resolvedSystemId")
            if (result != null) return@withContext result
        }

        if (md5.isNotEmpty()) {
            Log.i(TAG, "[$gameLogName] Searching ScreenScraper by MD5: $md5")
            val result = queryApi(context, "jeuInfos.php", "md5=$md5&systemeid=$resolvedSystemId")
            if (result != null) return@withContext result
        }

        if (crc.isNotEmpty() && crc != "DETECT" && crc != "00000000") {
            Log.i(TAG, "[$gameLogName] Searching ScreenScraper by CRC: $crc")
            val result = queryApi(context, "jeuInfos.php", "crc=$crc&systemeid=$resolvedSystemId")
            if (result != null) return@withContext result
        }

        val cleanName = PhoenixScannerUtils.cleanForSearch(romLabel)
        Log.i(TAG, "[$gameLogName] Searching ScreenScraper by Name: $cleanName")
        val result = queryApi(context, "jeuInfos.php", "romnom=${URLEncoder.encode(cleanName, "UTF-8")}&systemeid=$resolvedSystemId")
        
        Log.d(TAG, "[$gameLogName] ScreenScraper finished in ${System.currentTimeMillis() - startTotal}ms (Result: ${result != null})")
        return@withContext result
    }

    private suspend fun queryApiJson(context: Context, endpoint: String, params: String): String? = withContext(Dispatchers.IO) {
        apiSemaphore.withPermit {
            val startCall = System.currentTimeMillis()
            val (userId, userPass) = getCredentials(context)
            
            val isLegacy = userId == "reaper13"
            val authParams = if (isLegacy) {
                "devid=$userId&devpassword=$userPass"
            } else {
                "devid=phoenix&devpassword=retroplay&ssid=$userId&sspassword=$userPass"
            }

            val apiUrl = "https://api.screenscraper.fr/api2/$endpoint?$authParams&softname=$SOFTNAME&output=json&romtype=rom&$params"
            
            var connection: HttpURLConnection? = null
            try {
                connection = URL(apiUrl).openConnection() as HttpURLConnection
                connection.connectTimeout = 5000
                connection.readTimeout = 8000
                connection.requestMethod = "GET"
                
                val responseCode = connection.responseCode
                val duration = System.currentTimeMillis() - startCall
                
                if (responseCode == 429) {
                    Log.e(TAG, "ScreenScraper: 429 Too many requests (${duration}ms)")
                    return@withPermit null
                }
                
                val isError = responseCode != HttpURLConnection.HTTP_OK
                val stream = if (isError) connection.errorStream else connection.inputStream
                val responseStr = stream?.bufferedReader()?.use { it.readText() }
                
                if (isError) {
                    Log.e(TAG, "ScreenScraper: API Error $responseCode: $responseStr")
                } else {
                    Log.d(TAG, "ScreenScraper: Success 200 (${duration}ms) from $endpoint")
                    if (responseStr != null) {
                        val snippet = if (responseStr.length > 2000) responseStr.substring(0, 2000) + "..." else responseStr
                        Log.d(TAG, "JSON Response Snippet: $snippet")
                    }
                }
                
                responseStr
            } catch (e: Exception) {
                Log.e(TAG, "ScreenScraper: Failed: ${e.message}")
                null
            } finally {
                connection?.disconnect()
            }
        }
    }

    private suspend fun queryApi(context: Context, endpoint: String, params: String): Map<String, String>? {
        val json = queryApiJson(context, endpoint, params)
        return if (json != null) parseResponse(json) else null
    }

    suspend fun searchGames(
        context: Context,
        query: String,
        systemName: String = ""
    ): List<Map<String, String>> = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable(context)) return@withContext emptyList()
        val resolvedSystemId = resolveSystemId(systemName)
            // PHOENIX V22: Clean romLabel for better API matching
            // Remove everything in (...) or [...] and trim to get a clean title like "Grand Theft Auto"
            val rawLabel = query.ifEmpty { "" }
            val cleanLabelForSearch = rawLabel.replace(Regex("\\(.*?\\)|\\[.*?\\]"), "").trim()
            
            android.util.Log.d(TAG, "[$query] Final Search Query cleaned to: '$cleanLabelForSearch'")

            val json = queryApiJson(context, "jeuRecherche.php", "romtype=rom&recherche=${java.net.URLEncoder.encode(cleanLabelForSearch, "UTF-8")}${if (resolvedSystemId.isNotEmpty()) "&systemeid=$resolvedSystemId" else ""}")
        return@withContext if (json != null) parseMultiResponse(json, bypassFilter = true) else emptyList()
    }

    suspend fun searchGamesByFilename(
        context: Context,
        filename: String,
        systemName: String = ""
    ): List<Map<String, String>> = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable(context)) return@withContext emptyList()
        val resolvedSystemId = resolveSystemId(systemName)
        // Clean filename: remove extension but handle cryptic dots
        val cleanFilename = if (filename.contains(".")) filename.substringBeforeLast(".") else filename
        val json = queryApiJson(context, "jeuInfos.php", "romnom=${URLEncoder.encode(cleanFilename, "UTF-8")}${if (resolvedSystemId.isNotEmpty()) "&systemeid=$resolvedSystemId" else ""}")
        return@withContext if (json != null) parseMultiResponse(json, bypassFilter = true) else emptyList()
    }

    private fun parseResponse(json: String, bypassFilter: Boolean = false): Map<String, String>? {
        try {
            val root = gson.fromJson(json, JsonObject::class.java)
            val response = root.getAsJsonObject("response") ?: return null
            val jeu = if (response.has("jeu")) response.getAsJsonObject("jeu")
            else if (response.has("jeux")) {
                val table = response.getAsJsonArray("jeux")
                if (table != null && table.size() > 0) table[0].asJsonObject else null
            } else null
            return if (jeu != null) extractMetadataFromJeu(jeu, bypassFilter) else null
        } catch (e: Exception) { return null }
    }

    private fun parseMultiResponse(json: String, bypassFilter: Boolean = false): List<Map<String, String>> {
        val results = mutableListOf<Map<String, String>>()
        try {
            val root = gson.fromJson(json, JsonObject::class.java)
            val response = root.getAsJsonObject("response") ?: return emptyList()
            val jeux = if (response.has("jeux")) response.getAsJsonArray("jeux")
            else if (response.has("jeu")) com.google.gson.JsonArray().apply { add(response.getAsJsonObject("jeu")) }
            else null
            jeux?.forEach { element -> extractMetadataFromJeu(element.asJsonObject, bypassFilter)?.let { results.add(it) } }
        } catch (e: Exception) {}
        return results
    }

    suspend fun getGameById(context: Context, ssId: String, systemName: String = ""): Map<String, String>? {
        if (!isNetworkAvailable(context) || ssId.isEmpty()) return null
        val resolvedSystemId = resolveSystemId(systemName)
        val json = queryApiJson(context, "jeuInfos.php", "id=$ssId${if (resolvedSystemId.isNotEmpty()) "&systemeid=$resolvedSystemId" else ""}")
        return if (json != null) parseResponse(json, bypassFilter = true) else null
    }

    suspend fun getGameByHash(context: Context, md5: String = "", crc: String = "", systemName: String = ""): Map<String, String>? {
        if (!isNetworkAvailable(context)) return null
        val resolvedSystemId = resolveSystemId(systemName)
        val params = when {
            md5.isNotEmpty() -> "md5=$md5"
            crc.isNotEmpty() && crc != "00000000" -> "crc=$crc"
            else -> return null
        }
        val json = queryApiJson(context, "jeuInfos.php", "$params${if (resolvedSystemId.isNotEmpty()) "&systemeid=$resolvedSystemId" else ""}")
        return if (json != null) parseResponse(json, bypassFilter = true) else null
    }

    private fun extractMetadataFromJeu(jeu: JsonObject, bypassFilter: Boolean = false): Map<String, String>? {
        val ssId = jeu.get("id")?.asString ?: "unknown"
        try {
            val metadata = mutableMapOf<String, String>()
            metadata["ss_id"] = ssId
            
            val parentId = jeu.get("parentid")?.asString ?: ""
            if (parentId.isNotEmpty() && parentId != "0") {
                metadata["isBootleg"] = "true"
            }

            // 1. NAME EXTRACTION
            val noms = if (jeu.has("noms") && jeu.get("noms").isJsonArray) jeu.getAsJsonArray("noms") else null
            if (noms != null && noms.size() > 0) {
                var bestName = ""
                for (n in noms) {
                    if (!n.isJsonObject) continue
                    val obj = n.asJsonObject
                    val region = obj.get("region")?.asString?.lowercase() ?: ""
                    if (region == "us" || region == "wor" || region == "ss") {
                        bestName = obj.get("text")?.asString ?: ""
                        break
                    }
                }
                if (bestName.isEmpty()) {
                    for (n in noms) {
                        if (!n.isJsonObject) continue
                        val obj = n.asJsonObject
                        val lang = obj.get("langue")?.asString?.lowercase() ?: ""
                        if (lang == "fr") { bestName = obj.get("text")?.asString ?: ""; break }
                        if (lang == "en" && bestName.isEmpty()) bestName = obj.get("text")?.asString ?: ""
                    }
                }
                if (bestName.isNotEmpty()) metadata["name"] = bestName
            }

            // PHOENIX V22: STRICTOR VALIDATION
            // If we have no name or ID is unknown, this is a ghost result from jeuRecherche. Skip it.
            if (!metadata.containsKey("name") || ssId == "unknown") {
                Log.w(TAG, "ScreenScraper: Skipping ghost result (ID=$ssId, Name=${metadata["name"] ?: "NULL"})")
                return null
            }

            // 2. DATES
            val dates = if (jeu.has("dates") && jeu.get("dates").isJsonArray) jeu.getAsJsonArray("dates") else null
            if (dates != null && dates.size() > 0) {
                var bestDate = ""
                for (d in dates) {
                    if (!d.isJsonObject) continue
                    val region = d.asJsonObject.get("region")?.asString
                    if (region == "us" || region == "wor" || region == "ss") {
                        bestDate = d.asJsonObject.get("text")?.asString ?: ""; break
                    }
                }
                if (bestDate.isEmpty()) bestDate = dates[0].asJsonObject.get("text")?.asString ?: ""
                metadata["releaseDate"] = bestDate
            }

            // 3. SYNOPSIS
            val synopses = if (jeu.has("synopsis") && jeu.get("synopsis").isJsonArray) jeu.getAsJsonArray("synopsis") else null
            if (synopses != null && synopses.size() > 0) {
                var bestSyn = ""
                for (s in synopses) {
                    if (!s.isJsonObject) continue
                    if (s.asJsonObject.get("langue")?.asString == "fr") { bestSyn = s.asJsonObject.get("text")?.asString ?: ""; break }
                }
                if (bestSyn.isEmpty()) {
                     for (s in synopses) {
                        if (!s.isJsonObject) continue
                        if (s.asJsonObject.get("langue")?.asString == "en") { bestSyn = s.asJsonObject.get("text")?.asString ?: ""; break }
                    }
                }
                if (bestSyn.isEmpty()) bestSyn = synopses[0].asJsonObject.get("text")?.asString ?: ""
                metadata["description"] = bestSyn
            }

            // 4. GENRES
            val genres = if (jeu.has("genres") && jeu.get("genres").isJsonArray) jeu.getAsJsonArray("genres") else null
            if (genres != null && genres.size() > 0) {
                var bestGenre = ""
                for (g in genres) {
                    if (!g.isJsonObject) continue
                    val nomsG = g.asJsonObject.get("noms")?.let { if (it.isJsonArray) it.asJsonArray else null }
                    if (nomsG != null) {
                        for (ng in nomsG) {
                            if (!ng.isJsonObject) continue
                            val lang = ng.asJsonObject.get("langue")?.asString
                            if (lang == "fr") { bestGenre = ng.asJsonObject.get("text")?.asString ?: ""; break }
                            if (lang == "en" && bestGenre.isEmpty()) { bestGenre = ng.asJsonObject.get("text")?.asString ?: "" }
                        }
                    }
                    if (bestGenre.isNotEmpty()) break
                }
                if (bestGenre.isNotEmpty()) metadata["genre"] = bestGenre
            }

            // 5. PUBLISHER/DEVELOPER (Safe Object check)
            jeu.get("editeur")?.let { if (it.isJsonObject) it.asJsonObject.get("text")?.asString?.let { metadata["publisher"] = it } }
            jeu.get("developpeur")?.let { if (it.isJsonObject) it.asJsonObject.get("text")?.asString?.let { metadata["developer"] = it } }

            // 6. SYSTEM NAME
            jeu.get("systeme")?.let { if (it.isJsonObject) {
                val sysNames = it.asJsonObject.get("noms")?.let { if (it.isJsonArray) it.asJsonArray else null }
                if (sysNames != null) {
                    var bestSys = ""
                    for (sn in sysNames) {
                        if (!sn.isJsonObject) continue
                        if (sn.asJsonObject.get("langue")?.asString == "fr") { bestSys = sn.asJsonObject.get("text")?.asString ?: ""; break }
                        if (sn.asJsonObject.get("langue")?.asString == "en" && bestSys.isEmpty()) { bestSys = sn.asJsonObject.get("text")?.asString ?: "" }
                    }
                    if (bestSys.isEmpty() && sysNames.size() > 0) bestSys = sysNames[0].asJsonObject.get("text")?.asString ?: ""
                    metadata["system"] = bestSys
                }
            }}
            
            // 7. FRANCHISE
            val familles = if (jeu.has("familles") && jeu.get("familles").isJsonArray) jeu.getAsJsonArray("familles") else null
            if (familles != null && familles.size() > 0) {
                var bestFranchise = ""
                for (f in familles) {
                    if (!f.isJsonObject) continue
                    val nomsF = f.asJsonObject.get("noms")?.let { if (it.isJsonArray) it.asJsonArray else null }
                    if (nomsF != null) {
                        for (nf in nomsF) {
                            if (!nf.isJsonObject) continue
                            if (nf.asJsonObject.get("langue")?.asString == "fr") { bestFranchise = nf.asJsonObject.get("text")?.asString ?: ""; break }
                        }
                    }
                    if (bestFranchise.isNotEmpty()) break
                }
                if (bestFranchise.isNotEmpty()) metadata["franchise"] = bestFranchise
            }

            // 8. ARCADE SPECIFIC
            jeu.get("arcade")?.let { if (it.isJsonObject) {
                val arcade = it.asJsonObject
                arcade.get("resolution")?.let { if (it.isJsonObject) it.asJsonObject.get("orientation")?.asString?.let { metadata["orientation"] = it } }
                arcade.get("caracteristiques")?.let { if (it.isJsonObject) it.asJsonObject.get("input_buttons")?.asString?.let { metadata["arcadeButtons"] = it } }
            }}

            // 9. PLAYERS & RATING
            jeu.get("joueurs")?.let {
                if (it.isJsonObject) it.asJsonObject.get("text")?.asString?.let { metadata["players"] = it }
                else if (it.isJsonPrimitive) metadata["players"] = it.asString
                else Unit
            }
            jeu.get("note")?.let {
                if (it.isJsonObject) it.asJsonObject.get("text")?.asString?.let { 
                    metadata["rating"] = it
                    android.util.Log.i(TAG, "Extracted Rating: $it")
                }
                else if (it.isJsonPrimitive) {
                    metadata["rating"] = it.asString
                    android.util.Log.i(TAG, "Extracted Rating: ${it.asString}")
                }
                else Unit
            }
            
            if (bypassFilter) return metadata // Manual Search Case

            val config = currentConfig
            val filteredMetadata = mutableMapOf<String, String>()
            metadata["name"]?.let { filteredMetadata["name"] = it }
            if (config.scrapeSynopsis) (metadata["description"])?.let { filteredMetadata["description"] = PhoenixScannerUtils.cleanSynopsis(it) }
            if (config.scrapeDeveloper) metadata["developer"]?.let { filteredMetadata["developer"] = it }
            if (config.scrapePublisher) metadata["publisher"]?.let { filteredMetadata["publisher"] = it }
            if (config.scrapeGenre) metadata["genre"]?.let { filteredMetadata["genre"] = it }
            if (config.scrapeDate) metadata["releaseDate"]?.let { filteredMetadata["releaseDate"] = it }
            if (config.scrapePlayers) metadata["players"]?.let { filteredMetadata["players"] = it }
            if (config.scrapeSystem) metadata["system"]?.let { filteredMetadata["system"] = it }
            if (config.scrapeRating) metadata["rating"]?.let { filteredMetadata["rating"] = it }
            if (config.scrapeFranchise) metadata["franchise"]?.let { filteredMetadata["franchise"] = it }
            if (config.scrapeArcadeButtons) metadata["arcadeButtons"]?.let { filteredMetadata["arcadeButtons"] = it }
            if (config.scrapeOrientation) metadata["orientation"]?.let { filteredMetadata["orientation"] = it }
            metadata["isBootleg"]?.let { filteredMetadata["isBootleg"] = it }
            metadata["ss_id"]?.let { filteredMetadata["ss_id"] = it }

            // 9. LOG EXTRACTION RESULTS (PHOENIX V21: DEBUG)
            android.util.Log.i(TAG, "[ID:$ssId] Extracted: Name='${filteredMetadata["name"]}', SynopsisLen=${filteredMetadata["description"]?.length ?: 0}, Dev='${filteredMetadata["developer"]}', Pub='${filteredMetadata["publisher"]}', Rating='${filteredMetadata["rating"]}'")

            return if (filteredMetadata.isNotEmpty()) filteredMetadata else null
        } catch (e: Exception) { 
            Log.e(TAG, "ScreenScraper: Metadata extraction failed for ID $ssId : ${e.message}", e)
            return null 
        }
    }
}
