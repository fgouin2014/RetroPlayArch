package com.retroplayarch.browser.retroplay.service

import android.content.Context
import android.util.Log
import java.io.*
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Helper object to synchronize WASM assets (cores and frontend bundle) from LibRetro buildbot.
 * Handles the "split bundle" logic required by Phoenix libretro.js.
 */
object WasmDownloader {
    private const val TAG = "WasmDownloader"
    private const val BUILDBOT_EMSCRIPTEN_URL = "https://buildbot.libretro.com/nightly/emscripten/latest/"
    private const val BUILDBOT_FRONTEND_URL = "https://buildbot.libretro.com/assets/frontend/bundle.zip"
    
    private val ESSENTIAL_CORES = listOf(
        "fceumm", "snes9x", "genesis_plus_gx", "fbneo", "pcsx_rearmed", "mgba", "gambatte"
    )

    suspend fun syncWasmAssets(context: Context) = withContext(Dispatchers.IO) {
        val externalRoot = android.os.Environment.getExternalStorageDirectory()
        val wwwDir = File(externalRoot, "retroplayarch/www")
        if (!wwwDir.exists()) wwwDir.mkdirs()

        // 1. Sync Frontend Bundle
        syncWasmFrontend(wwwDir)

        // 2. Sync Essential Cores
        syncWasmCores(wwwDir)
    }

    private suspend fun syncWasmFrontend(wwwDir: File) {
        val frontendDir = File(wwwDir, "assets/frontend")
        if (!frontendDir.exists()) frontendDir.mkdirs()

        // Check if bundle parts already exist (check for 'aa' and 'am')
        val firstPart = File(frontendDir, "bundle.zip.aa")
        val lastPart = File(frontendDir, "bundle.zip.am")
        if (firstPart.exists() && lastPart.exists()) {
            Log.d(TAG, "Frontend bundle already present and split.")
            return
        }

        Log.i(TAG, "Downloading and splitting frontend bundle...")
        val tempBundle = File(wwwDir, "temp_bundle.zip")
        if (downloadFile(BUILDBOT_FRONTEND_URL, tempBundle)) {
            splitFile(tempBundle, frontendDir, "bundle.zip", 13)
            tempBundle.delete()
            Log.i(TAG, "Frontend bundle sync COMPLETE.")
        }
    }

    private suspend fun syncWasmCores(wwwDir: File) {
        val coresDir = File(wwwDir, "assets/cores")
        if (!coresDir.exists()) coresDir.mkdirs()

        ESSENTIAL_CORES.forEach { coreId ->
            val jsFile = File(coresDir, "${coreId}_libretro.js")
            val wasmFile = File(coresDir, "${coreId}_libretro.wasm")

            if (!jsFile.exists()) {
                Log.d(TAG, "Downloading WASM core wrapper: $coreId")
                downloadFile("$BUILDBOT_EMSCRIPTEN_URL${coreId}_libretro.js", jsFile)
            }
            if (!wasmFile.exists()) {
                Log.d(TAG, "Downloading WASM core binary: $coreId")
                downloadFile("$BUILDBOT_EMSCRIPTEN_URL${coreId}_libretro.wasm", wasmFile)
            }
        }
        
        // Generate a basic .index-xhr for BrowserFS if it doesn't exist
        val indexFile = File(coresDir, ".index-xhr")
        if (!indexFile.exists()) {
            val files = coresDir.listFiles()?.map { it.name } ?: emptyList()
            indexFile.writeText(files.joinToString("\n"))
        }
    }

    private fun downloadFile(urlString: String, destination: File): Boolean {
        return try {
            val url = URL(urlString)
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            connection.connect()

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                Log.e(TAG, "Failed to download $urlString: HTTP ${connection.responseCode}")
                return false
            }

            connection.inputStream.use { input ->
                destination.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Download error: $urlString", e)
            false
        }
    }

    private fun splitFile(source: File, targetDir: File, baseName: String, partCount: Int) {
        try {
            val totalSize = source.length()
            val partSize = totalSize / partCount
            val remaining = totalSize % partCount
            
            val inputStream = FileInputStream(source)
            val alphabet = "abcdefghijklmnopqrstuvwxyz"
            
            for (i in 0 until partCount) {
                val suffix = "a" + alphabet[i]
                val partFile = File(targetDir, "$baseName.$suffix")
                val currentPartSize = if (i == partCount - 1) partSize + remaining else partSize
                
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(8192)
                    var written: Long = 0
                    while (written < currentPartSize) {
                        val toRead = Math.min(buffer.size.toLong(), currentPartSize - written).toInt()
                        val read = inputStream.read(buffer, 0, toRead)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        written += read
                    }
                }
                Log.d(TAG, "Created split part: ${partFile.name} ($currentPartSize bytes)")
            }
            inputStream.close()
        } catch (e: Exception) {
            Log.e(TAG, "Splitting error", e)
        }
    }
}
