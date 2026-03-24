package com.retroplayarch.browser.retroplay.save

import android.content.Context
import android.content.SharedPreferences

/**
 * Manages the dynamic, verified mapping between a Core Filename (e.g. "mednafen_supafaust_libretro_android.so")
 * and its actual physical save directory name (e.g. "Supafaust").
 *
 * This replaces the static StrictCoreMapping.
 */
object VerifiedCoreMapping {

    private const val PREFS_NAME = "VerifiedCoreMap"
    
    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * Checks if a core has a verified mapping.
     */
    fun isVerified(context: Context, coreFileName: String): Boolean {
        return getPrefs(context).contains(coreFileName)
    }

    /**
     * Retrieves the verified folder name for a core.
     * Returns null if the core is still in "Probation" (not verified).
     */
    fun getVerifiedFolderName(context: Context, coreFileName: String): String? {
        return getPrefs(context).getString(coreFileName, null)
    }

    /**
     * Persists a verified mapping.
     * Call this when we have EVIDENCE (an actual save file) of where the core writes.
     *
     * @param coreFileName The filename of the core (key)
     * @param folderName The confirmed folder name (value), e.g. "Supafaust" or "snes9x"
     */
    fun verifyAndStore(context: Context, coreFileName: String, folderName: String) {
        val prefs = getPrefs(context)
        prefs.edit()
            .putString(coreFileName, folderName)
            .apply()
            
        android.util.Log.i("VerifiedCoreMap", "MAPPED: [$coreFileName] -> [$folderName]")
    }
    
    /**
     * Clears a mapping (useful for debugging or forced resets)
     */
    fun clearMapping(context: Context, coreFileName: String) {
        getPrefs(context).edit().remove(coreFileName).apply()
    }
}
