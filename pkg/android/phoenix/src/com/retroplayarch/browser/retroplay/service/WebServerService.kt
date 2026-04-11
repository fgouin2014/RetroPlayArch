package com.retroplayarch.browser.retroplay.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.retroplayarch.R
import java.io.*
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.NetworkInterface
import java.net.SocketException
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import com.retroplayarch.browser.preferences.util.UserPreferences
import com.retroplayarch.browser.preferences.util.ConfigFile
import com.retroplayarch.browser.retroplay.db.GameDatabase
import android.content.Context
import java.net.InetAddress

/**
 * A lightweight foreground service that runs an HTTP server on port 6666.
 * Specifically configured for LibRetro Emscripten Web Player with COOP/COEP headers.
 */
class WebServerService : Service() {
    private var serverSocket: ServerSocket? = null
    private var isRunning = false
    private val PORT = 8080
    private val TAG = "WebServerService"

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "onStartCommand called (isRunning=$isRunning)")
        if (!isRunning) {
            startForegroundService()
            startServer()
        }
        return START_STICKY
    }

    private fun startForegroundService() {
        Log.d(TAG, "startForegroundService() called")
        val channelId = "web_server_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Phoenix Web Server",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val ip = getLocalIpAddress()
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Phoenix Web Server")
            .setContentText("Serveur actif sur http://$ip:$PORT")
            .setSmallIcon(R.drawable.ic_cloud_download_24)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()

        Log.d(TAG, "Calling startForeground...")
        try {
            startForeground(1001, notification)
            Log.d(TAG, "startForeground() successful")
        } catch (e: Exception) {
            Log.e(TAG, "startForeground() FAILED", e)
        }
    }

    private fun startServer() {
        isRunning = true
        // PHOENIX: Asset deployment and indexing are now STATIC.
        // They only run on demand or during scan.
        Log.d(TAG, "startServer() thread launching...")
        thread(name = "WebServerThread") {
            try {
                Log.i(TAG, "Attempting to open ServerSocket on port $PORT")
                serverSocket = ServerSocket(PORT)
                Log.i(TAG, "SUCCESS: Server listening on port $PORT")
                
                while (isRunning) {
                    val client = serverSocket?.accept() ?: break
                    Log.d(TAG, "NEW CONNECTION: ${client.inetAddress.hostAddress}")
                    handleClient(client)
                }
            } catch (e: Exception) {
                Log.e(TAG, "CRITICAL SERVER ERROR", e)
                if (isRunning) isRunning = false
            } finally {
                isRunning = false
                Log.i(TAG, "Server thread finished")
            }
        }
    }

    fun deployEssentialAssetsInternal() {
        val externalRoot = android.os.Environment.getExternalStorageDirectory()
        val wwwDir = File(externalRoot, "retroplayarch/www")
        if (!wwwDir.exists()) wwwDir.mkdirs()

        // 1. Root assets
        val essentials = listOf("libretro.css", "core_list.js", "browserfs.min.js", "libretro.js", "index.html", "coi-serviceworker.js")
        essentials.forEach { fileName ->
            deploySingleAsset("webplayer/$fileName", File(wwwDir, fileName), overwrite = false)
        }

        // 2. Media subdirectory assets
        val mediaDir = File(wwwDir, "media")
        if (!mediaDir.exists()) mediaDir.mkdirs()
        
        val mediaAssets = listOf("canvas.png", "retroarch.ico")
        mediaAssets.forEach { fileName ->
            deploySingleAsset("webplayer/media/$fileName", File(mediaDir, fileName), overwrite = false)
        }
    }

    fun generateGameListsInternal() {
        generateGameLists(this)
    }

    private fun deploySingleAsset(assetPath: String, targetFile: File, overwrite: Boolean = false) {
        WebServerService.deploySingleAsset(this, assetPath, targetFile, overwrite)
    }

    private fun generateSystemPage(systemName: String, safeName: String, wwwDir: File, db: GameDatabase) {
        val games = runBlocking { db.gameDao().getGamesBySystemList(systemName) }
        val romsRoot = getRomsDirectory().absolutePath.removeSuffix("/") + "/"
        
        val html = StringBuilder()
        html.append("<!DOCTYPE html><html><head>")
        html.append("<meta charset='utf-8'><meta name='viewport' content='width=device-width, initial-scale=1'>")
        html.append("<title>$systemName</title>")
        html.append("<link rel='stylesheet' href='https://cdnjs.cloudflare.com/ajax/libs/twitter-bootstrap/4.0.0-alpha.3/css/bootstrap.min.css'>")
        html.append("<link rel='stylesheet' href='https://maxcdn.bootstrapcdn.com/font-awesome/4.6.0/css/font-awesome.min.css'>")
        html.append("<style>")
        html.append("body { background: #0f0f0f; color: #eee; font-family: 'Segoe UI', Roboto, sans-serif; }")
        html.append(".navbar-retro { background: #222; border-bottom: 2px solid #e91e63; padding: 10px 0; position: sticky; top: 0; z-index: 1000; }")
        html.append(".alphabet-bar { display: flex; flex-wrap: wrap; justify-content: center; background: #1a1a1a; padding: 10px; margin-bottom: 20px; }")
        html.append(".alphabet-bar button { background: none; border: 1px solid #333; color: #888; margin: 2px; min-width: 30px; border-radius: 4px; transition: 0.2s; }")
        html.append(".alphabet-bar button:hover, .alphabet-bar button.active { background: #e91e63; color: white; border-color: #e91e63; }")
        html.append(".game-card { background: #1e1e1e; border-radius: 8px; margin-bottom: 15px; overflow: hidden; transition: transform 0.2s; border: 1px solid #333; height: 100px; display: flex; }")
        html.append(".game-card:hover { transform: translateY(-2px); border-color: #e91e63; }")
        html.append(".game-thumb { width: 100px; height: 100px; object-fit: contain; background: #111; padding: 5px; flex-shrink: 0; }")
        html.append(".game-info { padding: 10px; flex-grow: 1; display: flex; flex-direction: column; justify-content: space-between; }")
        html.append(".game-title { font-size: 1rem; font-weight: 500; margin: 0; color: #fff; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }")
        html.append(".btn-play { background: #e91e63; color: white; border: none; padding: 5px 15px; border-radius: 4px; font-weight: bold; width: fit-content; text-decoration: none; }")
        html.append(".search-box { margin-bottom: 15px; background: #1a1a1a; border: 1px solid #333; color: white; border-radius: 20px; padding: 10px 20px; width: 100%; outline: none; }")
        html.append("</style></head><body>")

        html.append("<div class='navbar-retro'><div class='container'>")
        html.append("<div style='display:flex; align-items:center;'><a href='systems.html' style='color:#e91e63; margin-right:20px;'><span class='fa fa-chevron-left'></span> BACK</a>")
        html.append("<h1 class='text-center' style='color:#e91e63; font-weight:bold; flex-grow:1; margin:0;'>$systemName</h1></div>")
        html.append("</div></div>")

        html.append("<div class='container' style='padding-top:20px;'>")
        html.append("<input type='text' id='search' class='search-box' placeholder='Rechercher un jeu...'>")
        
        html.append("<div class='alphabet-bar' id='alphaBar'>")
        html.append("<button onclick='filterAlpha(\"ALL\")' class='active'>ALL</button>")
        ('A'..'Z').forEach { char -> html.append("<button onclick='filterAlpha(\"$char\")'>$char</button>") }
        html.append("<button onclick='filterAlpha(\"0-9\")'>#</button></div>")

        html.append("<div id='gameList' class='row'></div>")
        html.append("<div id='loading' class='text-center' style='padding:20px; display:none;'>Chargement...</div></div>")

        val gameData = games.map { game ->
            val relativePath = game.path.removePrefix(romsRoot)
            // Robust core extraction: handle empty or custom paths
            val coreFile = if (game.corePath.isNotEmpty()) {
                val base = game.corePath.substringAfterLast("/")
                if (base.contains("_libretro")) base.substringBeforeLast("_libretro")
                else base.substringBeforeLast(".")
            } else {
                // Guess based on system if possible, or leave for default
                when (systemName) {
                    "Nintendo - Nintendo Entertainment System" -> "fceumm"
                    "Super Nintendo Entertainment System" -> "snes9x"
                    "Sega - Mega Drive - Genesis" -> "genesis_plus_gx"
                    "Arcade" -> "fbneo"
                    "Sony - PlayStation" -> "pcsx_rearmed"
                    else -> ""
                }
            }

            val thumbPath = "/thumbnails/$systemName/Named_Boxarts/${game.name}.png"
            
            mapOf(
                "n" to game.name,
                "p" to "/roms/$relativePath",
                "t" to thumbPath,
                "c" to coreFile
            )
        }
        val gamesJson = com.google.gson.Gson().toJson(gameData)
        html.append("<script>const allGames = $gamesJson;")
        html.append("""
            let filteredGames = allGames;
            let displayedCount = 0;
            const increment = 50;
            let currentFilter = 'ALL';
            let currentSearch = '';

            function filterAlpha(letter) {
                currentFilter = letter;
                document.querySelectorAll('.alphabet-bar button').forEach(b => b.classList.remove('active'));
                event.target.classList.add('active');
                applyFilters();
            }

            document.getElementById('search').oninput = (e) => {
                currentSearch = e.target.value.toLowerCase();
                applyFilters();
            };

            function applyFilters() {
                filteredGames = allGames.filter(g => {
                    const matchesSearch = g.n.toLowerCase().includes(currentSearch);
                    if (!matchesSearch) return false;
                    if (currentFilter === 'ALL') return true;
                    if (currentFilter === '0-9') return /^\d/.test(g.n);
                    return g.n.toUpperCase().startsWith(currentFilter);
                });
                displayedCount = 0;
                document.getElementById('gameList').innerHTML = '';
                loadMore();
            }

            function loadMore() {
                const list = document.getElementById('gameList');
                const end = Math.min(displayedCount + increment, filteredGames.length);
                for (let i = displayedCount; i < end; i++) {
                    const g = filteredGames[i];
                    const card = document.createElement('div');
                    card.className = 'col-lg-6';
                    card.innerHTML = `
                        <div class="game-card">
                            <img src="${'$'}{g.t}" class="game-thumb" loading="lazy" onerror="this.src='media/canvas.png'">
                            <div class="game-info">
                                <h3 class="game-title" title="${'$'}{g.n}">${'$'}{g.n}</h3>
                                <a href="index.html?rom=${'$'}{encodeURIComponent(g.p)}&core=${'$'}{g.c}&start=1" class="btn-play">LANCER</a>
                            </div>
                        </div>
                    `;
                    list.appendChild(card);
                }
                displayedCount = end;
            }

            window.onscroll = () => {
                if ((window.innerHeight + window.scrollY) >= document.body.offsetHeight - 500) {
                    if (displayedCount < filteredGames.length) loadMore();
                }
            };
            applyFilters();
        """.trimIndent())
        html.append("</script></body></html>")
        File(wwwDir, "list_$safeName.html").writeText(html.toString())
    }


    private fun handleClient(socket: Socket) {
        thread(name = "WebClientThread") {
            try {
                val input = socket.getInputStream().bufferedReader()
                val requestLine = input.readLine() ?: return@thread
                val parts = requestLine.split(" ")
                if (parts.size < 2) return@thread

                val method = parts[0]
                val fullPath = parts[1]
                Log.d(TAG, "HTTP Request: $method $fullPath")
                
                // Read headers
                val headers = mutableMapOf<String, String>()
                var headerLine: String?
                while (input.readLine().also { headerLine = it } != null && headerLine!!.isNotBlank()) {
                    val headerParts = headerLine!!.split(": ", limit = 2)
                    if (headerParts.size == 2) {
                        headers[headerParts[0].lowercase()] = headerParts[1]
                    }
                }

                if (method == "GET" || method == "HEAD") {
                    serveFile(socket, fullPath, headOnly = (method == "HEAD"), headers = headers)
                } else {
                    sendResponse(socket, 405, "Method Not Allowed")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Client error", e)
            } finally {
                try {
                    socket.close()
                } catch (e: Exception) {}
            }
        }
    }

    private fun serveFile(socket: Socket, reqUrl: String, headOnly: Boolean = false, headers: Map<String, String> = emptyMap()) {
        val reqPath = reqUrl.substringBefore("?")
        val externalRoot = android.os.Environment.getExternalStorageDirectory()
        val wwwDir = File(externalRoot, "retroplayarch/www")
        
        // Decode and sanitize path
        val decodedPath = try {
            URLDecoder.decode(reqPath.substringBefore("?"), "UTF-8")
        } catch (e: Exception) {
            reqPath.substringBefore("?")
        }
        val cleanPath = decodedPath.replace("..", "").trimStart('/')
        
        // --- Handle virtual directories explicitly ---
        val romsDir = getRomsDirectory()
        val thumbDir = getThumbnailsDirectory()
        val systemDir = getSystemDirectory()

        val virtualDir: File? = when {
            cleanPath == "roms" || cleanPath == "roms/" -> romsDir
            cleanPath.startsWith("roms/") -> File(romsDir, cleanPath.removePrefix("roms/"))
            cleanPath == "thumbnails" || cleanPath == "thumbnails/" -> thumbDir
            cleanPath.startsWith("thumbnails/") -> File(thumbDir, cleanPath.removePrefix("thumbnails/"))
            cleanPath == "system" || cleanPath == "system/" -> systemDir
            cleanPath.startsWith("system/") -> File(systemDir, cleanPath.removePrefix("system/"))
            else -> null
        }

        if (virtualDir != null) {
            Log.d(TAG, "Virtual path '$cleanPath' -> ${virtualDir.absolutePath} (isDir=${virtualDir.isDirectory}, exists=${virtualDir.exists()})")
            if (virtualDir.isDirectory) {
                val listing = generateDirectoryListing(reqPath, virtualDir)
                sendResponse(socket, 200, "OK", "text/html", listing.toByteArray(Charsets.UTF_8), cacheControl = "no-cache")
                return
            }
            // It's a file inside a virtual path — fall through to file serving below
            if (virtualDir.exists() && virtualDir.isFile()) {
                val mimeType = getMimeType(virtualDir.name)
                Log.d(TAG, "Serving virtual file: ${virtualDir.name} ($mimeType)")
                try {
                    val cacheControl = getCacheControl(virtualDir.name)
                    val lastModified = virtualDir.lastModified()
                    val eTag = "\"${virtualDir.length()}-${lastModified}\""
                    
                    // 304 Not Modified check
                    if (headers["if-none-match"] == eTag) {
                        sendResponse(socket, 304, "Not Modified", cacheControl = cacheControl, lastModified = lastModified, eTag = eTag)
                        return
                    }

                    val stream = if (headOnly) null else FileInputStream(virtualDir)
                    stream.use { input ->
                        sendResponse(socket, 200, "OK", mimeType, virtualDir.length(), input, cacheControl = cacheControl, lastModified = lastModified, eTag = eTag)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error reading virtual file: ${virtualDir.absolutePath}", e)
                    sendResponse(socket, 500, "Internal Server Error")
                }
            } else {
                // No such file — if it's a missing index.html, serve parent directory listing
                if (virtualDir.name == "index.html" && !virtualDir.exists()) {
                    val parentDir = virtualDir.parentFile ?: run {
                        sendResponse(socket, 404, "Not Found", "text/plain", "404: index.html".toByteArray())
                        return
                    }
                    val listing = generateDirectoryListing(reqPath.removeSuffix("index.html"), parentDir)
                    sendResponse(socket, 200, "OK", "text/html", listing.toByteArray(Charsets.UTF_8), cacheControl = "no-cache")
                } else {
                    Log.w(TAG, "Virtual file NOT FOUND: ${virtualDir.absolutePath}")
                    sendResponse(socket, 404, "Not Found", "text/plain", "404: ${virtualDir.name}".toByteArray())
                }
            }
            return
        }

        // --- Serve static files from www ---
        val file: File = when {
            cleanPath.isEmpty() -> wwwDir
            cleanPath == "analytics.js" -> {
                val dummy = File(wwwDir, "analytics.js")
                if (!dummy.exists()) dummy.writeText("// retroplayarch dummy analytics")
                dummy
            }
            else -> File(wwwDir, cleanPath)
        }

        // If it's a directory, try index.html first, then show a directory listing
        var finalFile = file
        if (finalFile.isDirectory) {
            val indexHtml = File(finalFile, "index.html")
            if (indexHtml.exists()) {
                finalFile = indexHtml
            } else {
                val listing = generateDirectoryListing(reqPath, finalFile)
                sendResponse(socket, 200, "OK", "text/html", listing.toByteArray(Charsets.UTF_8), cacheControl = "no-cache")
                return
            }
        }

        Log.d(TAG, "Resolving '$reqPath' -> ${finalFile.absolutePath}")

        if (finalFile.exists() && finalFile.isFile()) {
            val mimeType = getMimeType(finalFile.name)
            Log.d(TAG, "Serving: ${finalFile.name} ($mimeType) - ${finalFile.length()} bytes")
            try {
                val cacheControl = getCacheControl(finalFile.name)
                val lastModified = finalFile.lastModified()
                val etag = "\"${finalFile.length()}-${finalFile.lastModified()}\""
                Log.d(TAG, "Serving: ${finalFile.name} | ETag: $etag | Cache-Control: $cacheControl")

                val ifNoneMatch = headers["if-none-match"]
                if (ifNoneMatch != null && (ifNoneMatch == etag || ifNoneMatch == "W/$etag")) {
                    Log.d(TAG, "304 Not Modified: ${finalFile.name}")
                    sendResponse(socket, 304, "Not Modified", cacheControl = cacheControl, lastModified = lastModified, eTag = etag)
                    return
                }

                val stream = if (headOnly) null else FileInputStream(finalFile)
                stream.use { input ->
                    sendResponse(socket, 200, "OK", mimeType, finalFile.length(), input, cacheControl = cacheControl, lastModified = lastModified, eTag = etag)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Read error: ${finalFile.absolutePath}", e)
                sendResponse(socket, 500, "Internal Server Error")
            }
        } else {
            Log.w(TAG, "NOT FOUND: '$reqPath' -> ${finalFile.absolutePath}")
            sendResponse(socket, 404, "Not Found", "text/plain", "Phoenix Web Server: 404 Not Found (${finalFile.name})".toByteArray())
        }
    }

    private fun generateDirectoryListing(urlPath: String, dir: File): String {
        val cleanUrl = if (urlPath.endsWith("/")) urlPath else "$urlPath/"
        val entries = (dir.listFiles() ?: emptyArray()).sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))

        val rows = buildString {
            // Parent directory link
            if (cleanUrl != "/") {
                val parent = cleanUrl.trimEnd('/').substringBeforeLast('/').let { if (it.isEmpty()) "/" else "$it/" }
                append("<tr><td><a href=\"$parent\">../</a></td><td>-</td><td>-</td></tr>\n")
            }
            for (entry in entries) {
                val name = if (entry.isDirectory) "${entry.name}/" else entry.name
                val href = "$cleanUrl${java.net.URLEncoder.encode(entry.name, "UTF-8").replace("+", "%20")}${if (entry.isDirectory) "/" else ""}"
                val size = if (entry.isDirectory) "-" else formatFileSize(entry.length())
                val date = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(entry.lastModified()))
                append("<tr><td><a href=\"$href\">$name</a></td><td>$date</td><td>$size</td></tr>\n")
            }
        }

        return """<!DOCTYPE html>
<html><head>
<meta charset="utf-8">
<title>Index of $cleanUrl</title>
<style>
  body { font-family: monospace; background: #1a1a1a; color: #ccc; margin: 20px; }
  h1 { color: #e91e63; border-bottom: 1px solid #444; padding-bottom: 10px; font-size: 1.2rem; }
  table { width: 100%; border-collapse: collapse; }
  th { text-align: left; color: #e91e63; border-bottom: 1px solid #333; padding: 4px 10px; }
  td { padding: 3px 10px; border-bottom: 1px solid #222; }
  a { color: #4fc3f7; text-decoration: none; }
  a:hover { text-decoration: underline; color: #e91e63; }
  td:nth-child(2) { color: #666; }
  td:nth-child(3) { text-align: right; color: #888; }
</style></head><body>
<h1>Index of $cleanUrl</h1>
<table>
<tr><th>Name</th><th>Last Modified</th><th>Size</th></tr>
$rows
</table>
<hr><address>Phoenix Web Server / RetroPlayArch</address>
</body></html>"""
    }

    private fun formatFileSize(bytes: Long): String = when {
        bytes < 1024 -> "${bytes}B"
        bytes < 1024 * 1024 -> "${bytes / 1024}K"
        bytes < 1024 * 1024 * 1024 -> "${bytes / (1024 * 1024)}M"
        else -> "${bytes / (1024 * 1024 * 1024)}G"
    }

    private fun getRomsDirectory(): File {
        val prefs = getSharedPreferences("RetroPlayPrefs", Context.MODE_PRIVATE)
        val path = prefs.getString("last_scan_path", null)
            ?: File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/roms").absolutePath
        return File(path)
    }

    private fun getThumbnailsDirectory(): File {
        val configPath = UserPreferences.getDefaultConfigPath(this)
        val config = ConfigFile(configPath)
        val path = config.getString("thumbnails_directory")
            ?: File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/thumbnails").absolutePath
        return File(path)
    }

    private fun getSystemDirectory(): File {
        val configPath = UserPreferences.getDefaultConfigPath(this)
        val config = ConfigFile(configPath)
        val path = config.getString("system_directory")
            ?: File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/system").absolutePath
        return File(path)
    }

    private fun getCacheControl(fileName: String): String {
        return when {
            fileName.endsWith(".html") || fileName.endsWith(".json") -> "no-cache, no-store, must-revalidate"
            fileName.endsWith(".js") || fileName.endsWith(".wasm") || fileName.contains("bundle.zip") || 
            fileName.endsWith(".css") || fileName.endsWith(".png") || fileName.endsWith(".ico") -> "max-age=31536000, public"
            else -> "max-age=3600, public"
        }
    }

    private fun getMimeType(fileName: String): String {
        return when (fileName.substringAfterLast(".", "").lowercase()) {
            "html", "htm" -> "text/html"
            "js" -> "application/javascript"
            "css" -> "text/css"
            "wasm" -> "application/wasm"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "svg" -> "image/svg+xml"
            "json" -> "application/json"
            "txt" -> "text/plain"
            "ico" -> "image/x-icon"
            "zip" -> "application/zip"
            "7z" -> "application/x-7z-compressed"
            else -> {
                if (fileName.contains(".zip.")) "application/zip"
                else "application/octet-stream"
            }
        }
    }

    private fun getLocalIpAddress(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val networkInterface = interfaces.nextElement()
                val addresses = networkInterface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val address = addresses.nextElement()
                    // Check for non-loopback IPv4 address
                    val host = address.hostAddress
                    if (!address.isLoopbackAddress && !address.isLinkLocalAddress && host != null && host.contains('.')) {
                        return host
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting IP address", e)
        }
        return "localhost"
    }

    private fun sendResponse(socket: Socket, code: Int, status: String, mimeType: String = "text/plain", contentLength: Long = 0, inputStream: InputStream? = null, cacheControl: String? = null, lastModified: Long = 0, eTag: String? = null) {
        try {
            val out = socket.getOutputStream()
            val writer = out.bufferedWriter()
            writer.write("HTTP/1.1 $code $status\r\n")
            
            val sdf = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", java.util.Locale.US)
            sdf.timeZone = java.util.TimeZone.getTimeZone("GMT")
            writer.write("Date: ${sdf.format(java.util.Date())}\r\n")

            writer.write("Content-Type: $mimeType\r\n")
            writer.write("Content-Length: $contentLength\r\n")
            if (cacheControl != null) {
                writer.write("Cache-Control: $cacheControl\r\n")
            }
            if (lastModified > 0) {
                writer.write("Last-Modified: ${sdf.format(java.util.Date(lastModified))}\r\n")
            }
            if (eTag != null) {
                writer.write("ETag: $eTag\r\n")
            }
            writer.write("Accept-Ranges: bytes\r\n")
            // SECURITY HEADERS REQUIRED FOR SHARED ARRAY BUFFER
            writer.write("Cross-Origin-Embedder-Policy: require-corp\r\n")
            writer.write("Cross-Origin-Opener-Policy: same-origin\r\n")
            writer.write("Cross-Origin-Resource-Policy: cross-origin\r\n")
            writer.write("Access-Control-Allow-Origin: *\r\n")
            writer.write("Server: PhoenixWebServer/1.0\r\n")
            writer.write("Connection: close\r\n")
            writer.write("\r\n")
            writer.flush()
            
            inputStream?.copyTo(out)
            out.flush()
        } catch (e: Exception) {
            if (e is SocketException && e.message?.contains("Broken pipe") == true) {
                Log.w(TAG, "Broken pipe: Client disconnected during transmission")
            } else {
                Log.e(TAG, "Error sending response", e)
            }
        }
    }
    
    // Legacy helper for small text responses
    private fun sendResponse(socket: Socket, code: Int, status: String, mimeType: String, body: ByteArray, cacheControl: String? = null, lastModified: Long = 0, eTag: String? = null) {
        sendResponse(socket, code, status, mimeType, body.size.toLong(), body.inputStream(), cacheControl = cacheControl, lastModified = lastModified, eTag = eTag)
    }

    fun generateRomIndexInternal() {
        try {
            val romsDir = getRomsDirectory()
            val wwwDir = File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/www")
            val indexFile = File(wwwDir, "roms_index.json")

            if (!romsDir.exists()) {
                Log.w(TAG, "ROMs directory not found: ${romsDir.absolutePath}")
                return
            }

            val indexMap = mutableMapOf<String, Any?>()
            val systemDirs = romsDir.listFiles()?.sortedBy { it.name } ?: emptyList()
            
            for (systemDir in systemDirs) {
                if (systemDir.isDirectory) {
                    val romsMap = mutableMapOf<String, Any?>()
                    val roms = systemDir.listFiles()?.sortedBy { it.name } ?: emptyList()
                    for (rom in roms) {
                        romsMap[rom.name] = null
                    }
                    indexMap[systemDir.name] = romsMap
                } else {
                    indexMap[systemDir.name] = null
                }
            }

            val gson = com.google.gson.GsonBuilder().serializeNulls().create()
            indexFile.writeText(gson.toJson(indexMap))
            
            val totalFiles = systemDirs.sumOf { if (it.isDirectory) (it.listFiles()?.size ?: 0) else 1 }
            Log.i(TAG, "SUCCESS: Generated roms_index.json — ${systemDirs.size} systems, $totalFiles total files")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate ROM index", e)
        }
    }

    fun generateSystemIndexInternal() {
        try {
            val systemDir = getSystemDirectory()
            val wwwDir = File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/www")
            val indexFile = File(wwwDir, "system_index.json")

            if (!systemDir.exists()) {
                Log.w(TAG, "System directory not found: ${systemDir.absolutePath}")
                return
            }

            val indexMap = mutableMapOf<String, Any?>()
            val files = systemDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name } ?: emptyList()
            
            for (file in files) {
                indexMap[file.name] = null
            }

            val gson = com.google.gson.GsonBuilder().serializeNulls().create()
            indexFile.writeText(gson.toJson(indexMap))
            Log.i(TAG, "SUCCESS: Generated system_index.json — ${files.size} files")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate system index", e)
        }
    }

    override fun onDestroy() {
        isRunning = false
        try {
            serverSocket?.close()
        } catch (e: Exception) {}
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val STATIC_TAG = "WebServerStatic"

        fun generateAll(context: Context) {
            thread(name = "WebServerIndexer") {
                try {
                    Log.i(STATIC_TAG, "Starting full web indexing...")
                    deployEssentialAssets(context)
                    
                    // PHOENIX: Trigger WASM Cloud Sync for missing cores/frontend
                    runBlocking {
                        WasmDownloader.syncWasmAssets(context)
                    }

                    generateGameLists(context)
                    // GameLists triggers RomIndex, which triggers SystemIndex
                    Log.i(STATIC_TAG, "Full web indexing completed successfully")
                } catch (e: Exception) {
                    Log.e(STATIC_TAG, "Web indexing failed", e)
                }
            }
        }

        fun deployEssentialAssets(context: Context) {
            val externalRoot = android.os.Environment.getExternalStorageDirectory()
            val wwwDir = File(externalRoot, "retroplayarch/www")
            if (!wwwDir.exists()) wwwDir.mkdirs()

            val essentials = listOf("libretro.css", "core_list.js", "browserfs.min.js", "libretro.js", "index.html", "coi-serviceworker.js")
            essentials.forEach { fileName ->
                deploySingleAsset(context, "webplayer/$fileName", File(wwwDir, fileName), overwrite = false)
            }

            val mediaDir = File(wwwDir, "media")
            if (!mediaDir.exists()) mediaDir.mkdirs()
            val mediaAssets = listOf("canvas.png", "retroarch.ico")
            mediaAssets.forEach { fileName ->
                deploySingleAsset(context, "webplayer/media/$fileName", File(mediaDir, fileName), overwrite = false)
            }
        }

        fun deploySingleAsset(context: Context, assetPath: String, targetFile: File, overwrite: Boolean = false) {
            if (!targetFile.exists() || overwrite) {
                try {
                    context.assets.open(assetPath).use { input ->
                        targetFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                } catch (e: Exception) {
                    Log.e(STATIC_TAG, "Failed to deploy $assetPath", e)
                }
            }
        }

        fun generateGameLists(context: Context) {
            try {
                val db = GameDatabase.getDatabase(context)
                val systems = runBlocking { db.gameDao().getDistinctSystems() }
                val wwwDir = File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/www")
                if (!wwwDir.exists()) wwwDir.mkdirs()

                val systemsHtml = StringBuilder()
                systemsHtml.append("<!DOCTYPE html><html><head>")
                systemsHtml.append("<meta charset='utf-8'><meta name='viewport' content='width=device-width, initial-scale=1'>")
                systemsHtml.append("<title>Phoenix Web Library</title>")
                systemsHtml.append("<link rel='stylesheet' href='https://cdnjs.cloudflare.com/ajax/libs/twitter-bootstrap/4.0.0-alpha.3/css/bootstrap.min.css'>")
                systemsHtml.append("<style>")
                systemsHtml.append("body { background: #0f0f0f; color: #eee; font-family: 'Segoe UI', Roboto, sans-serif; }")
                systemsHtml.append(".navbar-retro { background: #222; border-bottom: 2px solid #e91e63; padding: 10px 0; position: sticky; top: 0; z-index: 1000; }")
                systemsHtml.append(".system-card { background: #1e1e1e; border-radius: 8px; margin-bottom: 20px; overflow: hidden; border: 1px solid #333; transition: 0.2s; text-align: center; padding: 20px; cursor: pointer; text-decoration: none; display: block; color: inherit; }")
                systemsHtml.append(".system-card:hover { transform: scale(1.02); border-color: #e91e63; color: white; }")
                systemsHtml.append(".system-icon { font-size: 3rem; color: #e91e63; margin-bottom: 15px; }")
                systemsHtml.append("</style></head><body>")
                systemsHtml.append("<div class='navbar-retro'><div class='container'><h1 class='text-center' style='color:#e91e63;'>Phoenix Library</h1></div></div>")
                systemsHtml.append("<div class='container' style='padding-top:40px;'><div class='row'>")

                systems.forEach { systemName ->
                    val safeName = systemName.replace("[^a-zA-Z0-9]".toRegex(), "_")
                    systemsHtml.append("<div class='col-md-4 col-sm-6'><a href='list_$safeName.html' class='system-card'>")
                    systemsHtml.append("<div class='system-icon'><span class='fa fa-gamepad'></span></div>")
                    systemsHtml.append("<h3>$systemName</h3>")
                    systemsHtml.append("</a></div>")

                    generateSystemPage(context, systemName, safeName, wwwDir, db)
                }

                systemsHtml.append("</div></div></body></html>")
                File(wwwDir, "systems.html").writeText(systemsHtml.toString())
                File(wwwDir, "nes_test.html").writeText(systemsHtml.toString())

                generateRomIndex(context)
            } catch (e: Exception) {
                Log.e(STATIC_TAG, "Failed to generate system lists", e)
            }
        }

        private fun generateSystemPage(context: Context, systemName: String, safeName: String, wwwDir: File, db: GameDatabase) {
            val games = runBlocking { db.gameDao().getGamesBySystemList(systemName) }
            val romsRoot = getRomsDirectory(context).absolutePath.removeSuffix("/") + "/"
            
            val html = StringBuilder()
            html.append("<!DOCTYPE html><html><head>")
            html.append("<meta charset='utf-8'><meta name='viewport' content='width=device-width, initial-scale=1'>")
            html.append("<title>$systemName</title>")
            html.append("<link rel='stylesheet' href='https://cdnjs.cloudflare.com/ajax/libs/twitter-bootstrap/4.0.0-alpha.3/css/bootstrap.min.css'>")
            html.append("<link rel='stylesheet' href='https://maxcdn.bootstrapcdn.com/font-awesome/4.6.0/css/font-awesome.min.css'>")
            html.append("<style>")
            html.append("body { background: #0f0f0f; color: #eee; font-family: 'Segoe UI', Roboto, sans-serif; }")
            html.append(".navbar-retro { background: #222; border-bottom: 2px solid #e91e63; padding: 10px 0; position: sticky; top: 0; z-index: 1000; }")
            html.append(".alphabet-bar { display: flex; flex-wrap: wrap; justify-content: center; background: #1a1a1a; padding: 10px; margin-bottom: 20px; }")
            html.append(".alphabet-bar button { background: none; border: 1px solid #333; color: #888; margin: 2px; min-width: 30px; border-radius: 4px; transition: 0.2s; }")
            html.append(".alphabet-bar button:hover, .alphabet-bar button.active { background: #e91e63; color: white; border-color: #e91e63; }")
            html.append(".game-card { background: #1e1e1e; border-radius: 8px; margin-bottom: 15px; overflow: hidden; transition: transform 0.2s; border: 1px solid #333; height: 100px; display: flex; }")
            html.append(".game-card:hover { transform: translateY(-2px); border-color: #e91e63; }")
            html.append(".game-thumb { width: 100px; height: 100px; object-fit: contain; background: #111; padding: 5px; flex-shrink: 0; }")
            html.append(".game-info { padding: 10px; flex-grow: 1; display: flex; flex-direction: column; justify-content: space-between; }")
            html.append(".game-title { font-size: 1rem; font-weight: 500; margin: 0; color: #fff; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }")
            html.append(".btn-play { background: #e91e63; color: white; border: none; padding: 5px 15px; border-radius: 4px; font-weight: bold; width: fit-content; text-decoration: none; }")
            html.append(".search-box { margin-bottom: 15px; background: #1a1a1a; border: 1px solid #333; color: white; border-radius: 20px; padding: 10px 20px; width: 100%; outline: none; }")
            html.append("</style></head><body>")

            html.append("<div class='navbar-retro'><div class='container'>")
            html.append("<div style='display:flex; align-items:center;'><a href='systems.html' style='color:#e91e63; margin-right:20px;'><span class='fa fa-chevron-left'></span> BACK</a>")
            html.append("<h1 class='text-center' style='color:#e91e63; font-weight:bold; flex-grow:1; margin:0;'>$systemName</h1></div>")
            html.append("</div></div>")

            html.append("<div class='container' style='padding-top:20px;'>")
            html.append("<input type='text' id='search' class='search-box' placeholder='Rechercher un jeu...'>")
            
            html.append("<div class='alphabet-bar' id='alphaBar'>")
            html.append("<button onclick='filterAlpha(\"ALL\")' class='active'>ALL</button>")
            ('A'..'Z').forEach { char -> html.append("<button onclick='filterAlpha(\"$char\")'>$char</button>") }
            html.append("<button onclick='filterAlpha(\"0-9\")'>#</button></div>")

            html.append("<div id='gameList' class='row'></div>")
            html.append("<div id='loading' class='text-center' style='padding:20px; display:none;'>Chargement...</div></div>")

            val gameData = games.map { game ->
                val relativePath = game.path.removePrefix(romsRoot)
                val coreFile = if (game.corePath.isNotEmpty()) {
                    val base = game.corePath.substringAfterLast("/")
                    if (base.contains("_libretro")) base.substringBeforeLast("_libretro")
                    else base.substringBeforeLast(".")
                } else {
                    when (systemName) {
                        "Nintendo - Nintendo Entertainment System" -> "fceumm"
                        "Super Nintendo Entertainment System" -> "snes9x"
                        "Sega - Mega Drive - Genesis" -> "genesis_plus_gx"
                        "Arcade" -> "fbneo"
                        "Sony - PlayStation" -> "pcsx_rearmed"
                        else -> ""
                    }
                }
                val thumbPath = "/thumbnails/$systemName/Named_Boxarts/${game.name}.png"
                mapOf("n" to game.name, "p" to "/roms/$relativePath", "t" to thumbPath, "c" to coreFile)
            }
            val gson = com.google.gson.GsonBuilder().serializeNulls().create()
            html.append("<script>const allGames = ${gson.toJson(gameData)};")
            html.append("""
                let filteredGames = allGames;
                let displayedCount = 0;
                const increment = 50;
                let currentFilter = 'ALL';
                let currentSearch = '';

                function filterAlpha(letter) {
                    currentFilter = letter;
                    document.querySelectorAll('.alphabet-bar button').forEach(b => b.classList.remove('active'));
                    if (event) event.target.classList.add('active');
                    applyFilters();
                }

                document.getElementById('search').oninput = (e) => {
                    currentSearch = e.target.value.toLowerCase();
                    applyFilters();
                };

                function applyFilters() {
                    filteredGames = allGames.filter(g => {
                        const matchesSearch = g.n.toLowerCase().includes(currentSearch);
                        if (!matchesSearch) return false;
                        if (currentFilter === 'ALL') return true;
                        if (currentFilter === '0-9') return /^\d/.test(g.n);
                        return g.n.toUpperCase().startsWith(currentFilter);
                    });
                    displayedCount = 0;
                    document.getElementById('gameList').innerHTML = '';
                    loadMore();
                }

                function loadMore() {
                    const list = document.getElementById('gameList');
                    const end = Math.min(displayedCount + increment, filteredGames.length);
                    for (let i = displayedCount; i < end; i++) {
                        const g = filteredGames[i];
                        const card = document.createElement('div');
                        card.className = 'col-lg-6';
                        card.innerHTML = `
                            <div class="game-card">
                                <img src="${'$'}{g.t}" class="game-thumb" loading="lazy" onerror="this.src='media/canvas.png'">
                                <div class="game-info">
                                    <h3 class="game-title" title="${'$'}{g.n}">${'$'}{g.n}</h3>
                                    <a href="index.html?rom=${'$'}{encodeURIComponent(g.p)}&core=${'$'}{g.c}&start=1" class="btn-play">LANCER</a>
                                </div>
                            </div>
                        `;
                        list.appendChild(card);
                    }
                    displayedCount = end;
                }

                window.onscroll = () => {
                    if ((window.innerHeight + window.scrollY) >= document.body.offsetHeight - 500) {
                        if (displayedCount < filteredGames.length) loadMore();
                    }
                };
                applyFilters();
            """.trimIndent())
            html.append("</script></body></html>")
            File(wwwDir, "list_$safeName.html").writeText(html.toString())
        }

        fun generateRomIndex(context: Context) {
            val romsDir = getRomsDirectory(context)
            val wwwDir = File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/www")
            val indexFile = File(wwwDir, "roms_index.json")

            if (!romsDir.exists()) return

            val indexMap = mutableMapOf<String, Any?>()
            val systemDirs = romsDir.listFiles()?.sortedBy { it.name } ?: emptyList()
            for (systemDir in systemDirs) {
                if (systemDir.isDirectory) {
                    val romsMap = mutableMapOf<String, Any?>()
                    val roms = systemDir.listFiles()?.sortedBy { it.name } ?: emptyList()
                    for (rom in roms) {
                        romsMap[rom.name] = null
                    }
                    indexMap[systemDir.name] = romsMap
                } else {
                    indexMap[systemDir.name] = null
                }
            }

            val gson = com.google.gson.GsonBuilder().serializeNulls().create()
            indexFile.writeText(gson.toJson(indexMap))
            generateSystemIndex(context)
        }

        fun generateSystemIndex(context: Context) {
            val systemDir = getSystemDirectory(context)
            val wwwDir = File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/www")
            val indexFile = File(wwwDir, "system_index.json")
            if (!systemDir.exists()) return

            val indexMap = mutableMapOf<String, Any?>()
            val files = systemDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name } ?: emptyList()
            for (file in files) {
                indexMap[file.name] = null
            }

            val gson = com.google.gson.GsonBuilder().serializeNulls().create()
            indexFile.writeText(gson.toJson(indexMap))
        }
        

        private fun getRomsDirectory(context: Context): File {
            val prefs = context.getSharedPreferences("RetroPlayPrefs", Context.MODE_PRIVATE)
            val path = prefs.getString("last_scan_path", null) ?: File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/roms").absolutePath
            return File(path)
        }

        private fun getSystemDirectory(context: Context): File {
            val configPath = UserPreferences.getDefaultConfigPath(context)
            val config = ConfigFile(configPath)
            val path = config.getString("system_directory") ?: File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/system").absolutePath
            return File(path)
        }
    }
}
