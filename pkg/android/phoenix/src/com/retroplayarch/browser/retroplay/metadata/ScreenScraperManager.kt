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
        val userId = prefs.getString("ss_user_id", "phoenix_default") ?: "phoenix_default"
        val userPass = prefs.getString("ss_user_pass", "phoenix_pass") ?: "phoenix_pass"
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

    /**
     * Resolve system ID for ScreenScraper, with Arcade fallback to 75.
     */
    private fun resolveSystemId(systemName: String): String {
        val mapped = SYSTEM_MAPPING[systemName] ?: SYSTEM_MAPPING[ThumbnailDownloader.resolveLibretroSystemName(systemName)]
        if (mapped != null) return mapped
        
        // PHOENIX: Smart fallback for Arcade systems not in mapping
        val arcadeKeywords = listOf("arcade", "mame", "fbneo", "cps", "capcom", "neogeo", "neopocket", "konami", "taito", "namco", "midway", "technos", "irem", "dataeast")
        if (arcadeKeywords.any { systemName.contains(it, ignoreCase = true) }) {
            return "75" // Default Arcade/MAME ID
        }
        return ""
    }

    private val gson = Gson()

    suspend fun getMetadata(
        context: Context,
        romPath: String,
        systemName: String = "",
        md5: String = "",
        crc: String = "",
        romLabel: String = ""
    ): Map<String, String>? = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable(context)) {
            Log.w(TAG, "ScreenScraper: Network unavailable, skipping.")
            return@withContext null
        }

        val gameLogName = File(romPath).name
        val resolvedSystemId = resolveSystemId(systemName)
            
        val isArcade = resolvedSystemId == "142" || resolvedSystemId == "75" || resolvedSystemId == "213" || resolvedSystemId == "164" || resolvedSystemId == "165" || resolvedSystemId == "166"
        val startTotal = System.currentTimeMillis()

        val hasFullTitle = romLabel.contains(" ") || romLabel.length > 8
        if (hasFullTitle) {
            val lightResult = queryApi(context, "jeuRecherche.php", "recherche=${URLEncoder.encode(romLabel, "UTF-8")}&systemeid=$resolvedSystemId")
            if (lightResult != null) return@withContext lightResult
        }

        if (isArcade) {
            val romFileName = File(romPath).nameWithoutExtension
            val result = queryApi(context, "jeuInfos.php", "romnom=${URLEncoder.encode(romFileName, "UTF-8")}&systemeid=$resolvedSystemId")
            if (result != null) return@withContext result
        }

        // PHOENIX: MD5 and CRC now enabled for Arcade as well (MAME sets often match these)
        if (md5.isNotEmpty()) {
            val result = queryApi(context, "jeuInfos.php", "md5=$md5&systemeid=$resolvedSystemId")
            if (result != null) return@withContext result
        }

        if (crc.isNotEmpty() && crc != "DETECT" && crc != "00000000") {
            val result = queryApi(context, "jeuInfos.php", "crc=$crc&systemeid=$resolvedSystemId")
            if (result != null) return@withContext result
        }

        val cleanName = PhoenixScannerUtils.cleanForSearch(romLabel)
        val result = queryApi(context, "jeuInfos.php", "romnom=${URLEncoder.encode(cleanName, "UTF-8")}&systemeid=$resolvedSystemId")
        
        Log.d(TAG, "[$gameLogName] ScreenScraper finished in ${System.currentTimeMillis() - startTotal}ms (Result: ${result != null})")
        return@withContext result
    }

    private suspend fun queryApiJson(context: Context, endpoint: String, params: String): String? = apiSemaphore.withPermit {
        return withContext(Dispatchers.IO) {
            val (userId, userPass) = getCredentials(context)
            // PHOENIX: Use 'ssid' and 'sspassword' for user credentials. 'devid' is the application key.
            val apiUrl = "https://www.screenscraper.fr/api2/$endpoint?devid=phoenix&devpassword=retroplay&softname=$SOFTNAME&output=json&romtype=rom&ssid=$userId&sspassword=$userPass&$params"
            
            var connection: HttpURLConnection? = null
            try {
                connection = URL(apiUrl).openConnection() as HttpURLConnection
                connection.connectTimeout = 3000
                connection.readTimeout = 5000 
                connection.requestMethod = "GET"
                
                val responseCode = connection.responseCode
                if (responseCode == 429) return@withContext null
                
                val isError = responseCode != HttpURLConnection.HTTP_OK
                val stream = if (isError) connection.errorStream else connection.inputStream
                return@withContext stream?.bufferedReader()?.use { it.readText() }
            } catch (e: Exception) {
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
        val json = queryApiJson(context, "jeuRecherche.php", "recherche=${URLEncoder.encode(query, "UTF-8")}${if (resolvedSystemId.isNotEmpty()) "&systemeid=$resolvedSystemId" else ""}")
        return@withContext if (json != null) parseMultiResponse(json) else emptyList()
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
        return@withContext if (json != null) parseMultiResponse(json) else emptyList()
    }

    private fun parseResponse(json: String): Map<String, String>? {
        try {
            val root = gson.fromJson(json, JsonObject::class.java)
            val response = root.getAsJsonObject("response") ?: return null
            val jeu = if (response.has("jeu")) response.getAsJsonObject("jeu")
            else if (response.has("jeux")) {
                val table = response.getAsJsonArray("jeux")
                if (table != null && table.size() > 0) table[0].asJsonObject else null
            } else null
            return if (jeu != null) extractMetadataFromJeu(jeu) else null
        } catch (e: Exception) { return null }
    }

    private fun parseMultiResponse(json: String): List<Map<String, String>> {
        val results = mutableListOf<Map<String, String>>()
        try {
            val root = gson.fromJson(json, JsonObject::class.java)
            val response = root.getAsJsonObject("response") ?: return emptyList()
            val jeux = if (response.has("jeux")) response.getAsJsonArray("jeux")
            else if (response.has("jeu")) com.google.gson.JsonArray().apply { add(response.getAsJsonObject("jeu")) }
            else null
            jeux?.forEach { element -> extractMetadataFromJeu(element.asJsonObject)?.let { results.add(it) } }
        } catch (e: Exception) {}
        return results
    }

    private fun extractMetadataFromJeu(jeu: JsonObject): Map<String, String>? {
        try {
            val metadata = mutableMapOf<String, String>()
            jeu.get("id")?.asString?.let { metadata["ss_id"] = it }
            val parentId = jeu.get("parentid")?.asString ?: ""
            if (parentId.isNotEmpty() && parentId != "0") {
                metadata["isBootleg"] = "true"
            }


            val noms = jeu.getAsJsonArray("noms")
            if (noms != null && noms.size() > 0) {
                var bestName = ""
                for (n in noms) {
                    val lang = n.asJsonObject.get("langue")?.asString
                    if (lang == "fr") { bestName = n.asJsonObject.get("text")?.asString ?: ""; break }
                    if (lang == "en" && bestName.isEmpty()) { bestName = n.asJsonObject.get("text")?.asString ?: "" }
                }
                if (bestName.isEmpty()) bestName = noms[0].asJsonObject.get("text")?.asString ?: ""
                metadata["name"] = bestName
            }

            val dates = jeu.getAsJsonArray("dates")
            if (dates != null && dates.size() > 0) {
                var bestDate = ""
                for (d in dates) {
                    val region = d.asJsonObject.get("region")?.asString
                    if (region == "us" || region == "wor") { bestDate = d.asJsonObject.get("text")?.asString ?: ""; break }
                }
                if (bestDate.isEmpty()) bestDate = dates[0].asJsonObject.get("text")?.asString ?: ""
                metadata["releaseDate"] = bestDate
            }

            val synopses = jeu.getAsJsonArray("synopsis")
            if (synopses != null && synopses.size() > 0) {
                var bestSyn = ""
                for (s in synopses) {
                    if (s.asJsonObject.get("langue")?.asString == "fr") { bestSyn = s.asJsonObject.get("text")?.asString ?: ""; break }
                }
                if (bestSyn.isEmpty()) bestSyn = synopses[0].asJsonObject.get("text")?.asString ?: ""
                metadata["description"] = bestSyn
            }

            jeu.get("genres")?.asJsonArray?.let { gArray ->
                if (gArray.size() > 0) {
                    var bestGenre = ""
                    for (g in gArray) {
                        val nomsG = g.asJsonObject.getAsJsonArray("noms")
                        for (ng in nomsG) {
                            if (ng.asJsonObject.get("langue")?.asString == "fr") { bestGenre = ng.asJsonObject.get("text")?.asString ?: ""; break }
                        }
                        if (bestGenre.isNotEmpty()) break
                    }
                    metadata["genre"] = bestGenre
                }
            }

            jeu.get("editeur")?.asJsonObject?.get("text")?.asString?.let { metadata["publisher"] = it }
            jeu.get("developpeur")?.asJsonObject?.get("text")?.asString?.let { metadata["developer"] = it }

            jeu.get("systeme")?.asJsonObject?.get("noms")?.asJsonArray?.let { sysNames ->
                if (sysNames.size() > 0) {
                    var bestSys = ""
                    for (sn in sysNames) {
                        if (sn.asJsonObject.get("langue")?.asString == "fr") { bestSys = sn.asJsonObject.get("text")?.asString ?: ""; break }
                    }
                    if (bestSys.isEmpty()) bestSys = sysNames[0].asJsonObject.get("text")?.asString ?: ""
                    metadata["system"] = bestSys
                }
            }
            
            jeu.get("familles")?.asJsonArray?.let { fArray ->
                if (fArray.size() > 0) {
                    var bestFranchise = ""
                    for (f in fArray) {
                        val nomsF = f.asJsonObject.getAsJsonArray("noms")
                        for (nf in nomsF) {
                            if (nf.asJsonObject.get("langue")?.asString == "fr") { bestFranchise = nf.asJsonObject.get("text")?.asString ?: ""; break }
                        }
                        if (bestFranchise.isNotEmpty()) break
                    }
                    metadata["franchise"] = bestFranchise
                }
            }

            jeu.get("arcade")?.asJsonObject?.let { arcade ->
                arcade.get("resolution")?.asJsonObject?.get("orientation")?.asString?.let { metadata["orientation"] = it }
                arcade.get("caracteristiques")?.asJsonObject?.get("input_buttons")?.asString?.let { metadata["arcadeButtons"] = it }
            }

            jeu.get("joueurs")?.apply {
                if (isJsonObject) asJsonObject.get("text")?.asString?.let { metadata["players"] = it }
                else if (isJsonPrimitive) asString.let { metadata["players"] = it }
            }
            
            jeu.get("note")?.asString?.let { metadata["rating"] = it }
            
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


            return if (filteredMetadata.isNotEmpty()) filteredMetadata else null
        } catch (e: Exception) { return null }
    }
}
