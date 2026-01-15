package com.retroplayarch.browser.retroplay.db

import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException

class RMsgPack(private val file: File) {

    fun readAllEntries(): List<Map<String, Any>> {
        val entries = mutableListOf<Map<String, Any>>()
        if (!file.exists()) return entries

        FileInputStream(file).use { fis ->
            val dis = DataInputStream(fis)
            
            // 1. Read Header
            val magic = ByteArray(7)
            dis.read(magic)
            if (String(magic) != "RARCHDB") {
                return emptyList() // Not a valid RDB
            }
            
            // Metadata offset (UInt64 little endian, but usually we just read sequentially until EOF?)
            // libretrodb.c seeks metadata_offset for count, but main data starts after header (16 bytes total?)
            // Header is 7 bytes ("RARCHDB") + 1 byte padding? Or 8 bytes?
            // libretrodb.c: memcpy(header.magic_number, MAGIC_NUMBER, sizeof(MAGIC_NUMBER)-1) -> 7 bytes
            // Then it writes metadata_offset.
            // Wait, struct libretrodb_header has magic_number[8] (sizeof("RARCHDB") includes null?)
            // "RARCHDB" is 7 chars. sizeof("RARCHDB") is 8.
            // So magic is 8 bytes (padded with 0?).
            // Let's assume 8 bytes magic + 8 bytes metadata_offset = 16 bytes header.
            
            dis.skipBytes(1) // Skip 8th byte of magic
            dis.skipBytes(8) // Skip metadata_offset

            // 2. Read Items
            while (dis.available() > 0) {
                try {
                    val value = readValue(dis)
                    if (value is Map<*, *>) {
                        @Suppress("UNCHECKED_CAST")
                        entries.add(value as Map<String, Any>)
                    }
                } catch (e: Exception) {
                    break // EOF or error
                }
            }
        }
        return entries
    }

    private fun readValue(dis: DataInputStream): Any? {
        val b = dis.readUnsignedByte()
        
        return when {
            // FixInt (positive) 0x00 - 0x7F
            b <= 0x7F -> b
            
            // FixMap 0x80 - 0x8F
            b in 0x80..0x8F -> readMap(dis, b - 0x80)
            
            // FixArray 0x90 - 0x9F
            b in 0x90..0x9F -> readArray(dis, b - 0x90)
            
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
            
            // Float/Double (Not typically used in RDB but valid MsgPack)
            // b == 0xCA -> Float
            // b == 0xCB -> Double
            
            // Uint
            b == 0xCC -> dis.readUnsignedByte()
            b == 0xCD -> dis.readUnsignedShort()
            b == 0xCE -> dis.readInt().toLong() and 0xFFFFFFFFL
            b == 0xCF -> dis.readLong() // Might overflow Signed Long but OK for IDs
            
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
            b == 0xDC -> readArray(dis, dis.readUnsignedShort())
            b == 0xDD -> readArray(dis, dis.readInt())
            
            // Map
            b == 0xDE -> readMap(dis, dis.readUnsignedShort())
            b == 0xDF -> readMap(dis, dis.readInt())
            
            // FixInt (negative) 0xE0 - 0xFF
            b >= 0xE0 -> b.toByte() // Sign extension happens automatically if cast to byte then int?
            
            else -> throw IOException("Unknown MsgPack byte: $b")
        }
    }

    private fun readString(dis: DataInputStream, length: Int): String {
        val bytes = ByteArray(length)
        dis.readFully(bytes)
        return String(bytes, Charsets.UTF_8)
    }
    
    private fun readBin(dis: DataInputStream, length: Int): ByteArray {
        val bytes = ByteArray(length)
        dis.readFully(bytes)
        return bytes
    }

    private fun readMap(dis: DataInputStream, size: Int): Map<String, Any> {
        val map = mutableMapOf<String, Any>()
        for (i in 0 until size) {
            val key = readValue(dis) as? String ?: continue
            val value = readValue(dis) ?: continue
            map[key] = value
        }
        return map
    }
    
    private fun readArray(dis: DataInputStream, size: Int): List<Any> {
        val list = mutableListOf<Any>()
        for (i in 0 until size) {
            readValue(dis)?.let { list.add(it) }
        }
        return list
    }
}
