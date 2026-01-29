package com.retroplayarch.browser.retroplay.db

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object RDBManager {

    // Data Holder for System Cache
    private data class SystemIndex(
        val byName: Map<String, Map<String, Any>>,
        val byCrc: Map<String, Map<String, Any>>,
        val byCleanName: Map<String, Map<String, Any>>
    )

    private val systemCache = ConcurrentHashMap<String, SystemIndex>()
    // loadingSystems can be just a private set now, guarding with mutex is enough for the check-then-act
    private val loadingSystems = ConcurrentHashMap.newKeySet<String>() 
    private val mutex = Mutex()

    fun getMetadata(context: Context, systemName: String, gameLabel: String, crc: String? = null): Map<String, Any>? {
        val index = systemCache[systemName] ?: return null
        
        // Priority 1: CRC Match (Exact & Fastest)
        if (!crc.isNullOrEmpty() && crc != "DETECT" && crc != "00000000") {
             // RetroArch playlists sometimes uppercase CRC, ensure consistency
             val cleanCrc = crc.trim().uppercase()
             val entry = index.byCrc[cleanCrc]
             if (entry != null) return entry
        }
        
        // Priority 2: Exact Name Match
        if (index.byName.containsKey(gameLabel)) {
            return index.byName[gameLabel]
        }
        
        // Priority 3: Fuzzy / Clean Name Match
        // Remove parenthesis, brackets, and extra spaces.
        // e.g. "Super Mario Bros. (USA)" -> "Super Mario Bros."
        val cleanLabel = sanitizeName(gameLabel)
        if (index.byCleanName.containsKey(cleanLabel)) {
            return index.byCleanName[cleanLabel]
        }
        
        // Priority 4: Try matching filebase name if label fails (fallback)
        // (Not implemented here to keep it simple, but could be added)

        return null
    }

    suspend fun loadSystem(context: Context, systemName: String) {
        // Double-check optimization (fast path without lock)
        if (systemCache.containsKey(systemName)) return

        mutex.withLock {
            // Re-check state inside lock
            if (systemCache.containsKey(systemName) || loadingSystems.contains(systemName)) return
            
            loadingSystems.add(systemName)
            
            try {
                withContext(Dispatchers.IO) {
                    val rdbDir = File(context.applicationInfo.dataDir, "database/rdb")
                    val rdbFile = File(rdbDir, "$systemName.rdb")
                    
                    if (rdbFile.exists()) {
                        val entries = RMsgPack(rdbFile).readAllEntries()
                        
                        val mapName = HashMap<String, Map<String, Any>>()
                        val mapCrc = HashMap<String, Map<String, Any>>()
                        val mapClean = HashMap<String, Map<String, Any>>()
                        
                        entries.forEach { entry ->
                            // Index by Name
                            val name = entry["name"] as? String
                            if (name != null) {
                                mapName[name] = entry
                                
                                // Index by Clean Name
                                val clean = sanitizeName(name)
                                if (clean.isNotEmpty()) {
                                    // If collision, keep existing (usually first entry is 'World' or main region)
                                    // or overwrite? Let's keep first found for stability.
                                    if (!mapClean.containsKey(clean)) {
                                        mapClean[clean] = entry
                                    }
                                }
                            }
                            
                            // Index by CRC
                            val crc = entry["crc"] as? ByteArray
                            if (crc != null) {
                                 // Convert ByteArray to Hex String
                                 val crcString = crc.joinToString("") { "%02X".format(it) }
                                 mapCrc[crcString] = entry
                            } else {
                                 // Sometimes CRC is String in JSON/Map?
                                 val crcStr = entry["crc"] as? String
                                 if (crcStr != null) {
                                     mapCrc[crcStr.uppercase()] = entry
                                 }
                            }
                            
                            // Serial? (For PSX etc)
                            val serial = entry["serial"] as? String
                            if (serial != null) {
                                // mapCrc[serial.uppercase()] = entry // Reuse CRC map for Serial? 
                                // Or separate map. For simplicity, CRC map can hold Serials if keys don't collide.
                                // Serial is usually things like "SLUS-12345". CRC is 8 hex chars.
                                mapCrc[serial.trim().uppercase()] = entry
                            }
                        }
                        
                        systemCache[systemName] = SystemIndex(mapName, mapCrc, mapClean)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                loadingSystems.remove(systemName)
            }
        }
    }
    
    private fun sanitizeName(name: String): String {
        // Remove content in parenthesis () and brackets []
        // Regex: \s*[\(\[].*?[\)\]] matches " (USA)" or " [!]"
        // But we want to handle nested or multiple? usually they are sequential.
        // "Game (USA) (Rev 1)" -> "Game"
        
        // Simple approach: Take part before first ( or [
        var clean = name.substringBefore("(").substringBefore("[").trim()
        
        // Also remove "The " prefix? strict vs loose?
        // RetroArch usually sorts ignores "The", but display name includes it.
        // Let's stick to Region removal for now.
        
        return clean
    }
}
