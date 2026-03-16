package com.retroplayarch.browser.retroplay.db

import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * RMsgPack - Standard MessagePack reader for RetroArch Databases (.rdb).
 * PHOENIX: Enhanced with Asset fallback and robust EOF detection.
 */
class RMsgPack(private val inputStream: InputStream?) {
    constructor(file: File) : this(if (file.exists()) file.inputStream() else null)

    fun processEntries(keyFilter: (String) -> Boolean = { true }, onEntry: (Map<String, Any>) -> Unit) {
        val stream = inputStream ?: return

        stream.use { fis ->
            val dis = DataInputStream(java.io.BufferedInputStream(fis, 65536))
            
            // 1. Read Header (16 bytes total)
            val magic = ByteArray(7)
            dis.readFully(magic)
            if (String(magic) != "RARCHDB") {
                return
            }
            
            dis.skipBytes(1) // Padding (8th byte of magic)
            dis.skipBytes(8) // Metadata offset (discarded)

            // 2. Read Items until EOF
            try {
                while (true) {
                    val value = readValue(dis, keyFilter)
                    if (value is Map<*, *>) {
                        @Suppress("UNCHECKED_CAST")
                        onEntry(value as Map<String, Any>)
                    }
                }
            } catch (e: EOFException) {
                // Done reading successfully
            } catch (e: Exception) {
                android.util.Log.e("RMsgPack", "Error reading RDB entries", e)
            }
        }
    }

    fun readAllEntries(): List<Map<String, Any>> {
        val entries = mutableListOf<Map<String, Any>>()
        processEntries(onEntry = { entries.add(it) })
        return entries
    }

    private fun readValue(dis: DataInputStream, keyFilter: (String) -> Boolean): Any? {
        val b = dis.readUnsignedByte()
        
        return when {
            // FixInt (positive) 0x00 - 0x7F
            b <= 0x7F -> b
            
            // FixMap 0x80 - 0x8F
            b in 0x80..0x8F -> readMap(dis, b - 0x80, keyFilter)
            
            // FixArray 0x90 - 0x9F
            b in 0x90..0x9F -> readArray(dis, b - 0x90, keyFilter)
            
            // FixStr 0xA0 - 0xBF
            b in 0xA0..0xBF -> readString(dis, b - 0xA0)
            
            // Nil 0xC0
            b == 0xC0 -> null
            
            // Boolean
            b == 0xC2 -> false
            b == 0xC3 -> true
            
            // Bin
            b == 0xC4 -> readBin(dis, dis.readUnsignedByte())
            b == 0xC5 -> readBin(dis, dis.readUnsignedShort())
            b == 0xC6 -> readBin(dis, dis.readInt())
            
            // Uint
            b == 0xCC -> dis.readUnsignedByte()
            b == 0xCD -> dis.readUnsignedShort()
            b == 0xCE -> dis.readInt().toLong() and 0xFFFFFFFFL
            b == 0xCF -> dis.readLong()
            
            // Int
            b == 0xD0 -> dis.readByte()
            b == 0xD1 -> dis.readShort()
            b == 0xD2 -> dis.readInt()
            b == 0xD3 -> dis.readLong()
            
            // String
            b == 0xD9 -> readString(dis, dis.readUnsignedByte())
            b == 0xDA -> readString(dis, dis.readUnsignedShort())
            b == 0xDB -> readString(dis, dis.readInt())
            
            // Array
            b == 0xDC -> readArray(dis, dis.readUnsignedShort(), keyFilter)
            b == 0xDD -> readArray(dis, dis.readInt(), keyFilter)
            
            // Map
            b == 0xDE -> readMap(dis, dis.readUnsignedShort(), keyFilter)
            b == 0xDF -> readMap(dis, dis.readInt(), keyFilter)
            
            // FixInt (negative) 0xE0 - 0xFF
            b >= 0xE0 -> b.toByte()
            
            else -> throw IOException("Unknown MsgPack byte: $b")
        }
    }

    private val bufferThreadLocal = object : ThreadLocal<ByteArray>() {
        override fun initialValue(): ByteArray = ByteArray(4096)
    }

    private fun getBuffer(length: Int): ByteArray {
        val buf = bufferThreadLocal.get()
        return if (length <= buf.size) buf else ByteArray(length)
    }

    private fun readString(dis: DataInputStream, length: Int): String {
        if (length == 0) return ""
        val buffer = getBuffer(length)
        dis.readFully(buffer, 0, length)
        return String(buffer, 0, length, Charsets.UTF_8)
    }
    
    private fun readBin(dis: DataInputStream, length: Int): ByteArray {
        val bytes = ByteArray(length)
        dis.readFully(bytes)
        return bytes
    }

    private val keyCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun getCachedKey(key: String): String {
        return keyCache.getOrPut(key) { key }
    }

    private fun readMap(dis: DataInputStream, size: Int, keyFilter: (String) -> Boolean): Map<String, Any> {
        val map = mutableMapOf<String, Any>()
        for (i in 0 until size) {
            val key = readValue(dis, keyFilter)
            val value = readValue(dis, keyFilter)
            
            if (key is String && value != null) {
                if (keyFilter(key)) {
                    map[getCachedKey(key)] = value
                }
            }
        }
        return map
    }
    
    private fun readArray(dis: DataInputStream, size: Int, keyFilter: (String) -> Boolean): List<Any> {
        val list = mutableListOf<Any>()
        for (i in 0 until size) {
            readValue(dis, keyFilter)?.let { list.add(it) }
        }
        return list
    }
}
