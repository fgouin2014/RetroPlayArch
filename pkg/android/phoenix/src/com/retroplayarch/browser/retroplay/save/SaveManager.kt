package com.retroplayarch.browser.retroplay.save

import android.content.Context
import java.io.File
import java.util.regex.Pattern
import com.retroplayarch.browser.preferences.util.UserPreferences
import com.retroplayarch.browser.preferences.util.ConfigFile

object SaveManager {

    data class SaveState(
        val file: File,
        val slotIndex: Int, // -1 for Auto
        val timestamp: Long,
        val screenshotPath: String? = null
    )

    fun getStates(context: Context, gamePath: String, coreName: String?): List<SaveState> {
        // Reverted to stub as requested. Feature disabled.
        return emptyList()
    }

    // Helper to debug path resolution (Stubbed)
    fun getSaveDirectory(context: Context, gamePath: String, coreName: String?): File {
        return File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/states")
    }

    fun deleteState(state: SaveState): Boolean {
        return false
    }

    fun hasSaves(context: Context, gamePath: String, coreName: String? = null): Boolean {
        try {
            // Using SaveHelper to check. Note: This performs I/O on the calling thread.
            // Ideally should be cached or async.
            val result = SaveHelper.scanGameSaves(context, gamePath, coreName ?: "")
            return result.first.states.isNotEmpty() || result.first.saves.isNotEmpty()
        } catch (e: Exception) {
            e.printStackTrace()
            return false
        }
    }
}
