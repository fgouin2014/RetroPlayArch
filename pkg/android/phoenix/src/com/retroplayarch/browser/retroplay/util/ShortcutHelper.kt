package com.retroplayarch.browser.retroplay.util

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import com.retroplayarch.R

/**
 * Utility to manage dynamic Android App Shortcuts.
 */
object ShortcutHelper {

    private const val SHORTCUT_STOP_ID = "stop_emulation"

    /**
     * Adds a dynamic shortcut to stop the currently running emulation.
     * Requires API 25+.
     */
    fun addStopShortcut(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return

        try {
            val shortcutManager = context.getSystemService(ShortcutManager::class.java) ?: return
            
            val intent = Intent(context, StopEmulationActivity::class.java)
            intent.action = Intent.ACTION_RUN
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

            val shortcut = ShortcutInfo.Builder(context, SHORTCUT_STOP_ID)
                .setShortLabel("Arrêter l'émulation")
                .setLongLabel("Arrêter l'émulation en cours")
                .setIcon(Icon.createWithResource(context, R.drawable.ic_close_24)) // Using existing ic_close_24
                .setIntent(intent)
                .build()

            shortcutManager.addDynamicShortcuts(listOf(shortcut))
            android.util.Log.d("ShortcutHelper", "Dynamic 'Stop' shortcut added.")
        } catch (e: Exception) {
            android.util.Log.e("ShortcutHelper", "Failed to add dynamic shortcut", e)
        }
    }

    /**
     * Removes the "Stop Emulation" dynamic shortcut.
     */
    fun removeStopShortcut(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return

        try {
            val shortcutManager = context.getSystemService(ShortcutManager::class.java) ?: return
            shortcutManager.removeDynamicShortcuts(listOf(SHORTCUT_STOP_ID))
            android.util.Log.d("ShortcutHelper", "Dynamic 'Stop' shortcut removed.")
        } catch (e: Exception) {
            android.util.Log.e("ShortcutHelper", "Failed to remove dynamic shortcut", e)
        }
    }
}
