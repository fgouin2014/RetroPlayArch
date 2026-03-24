package com.retroplayarch.browser.retroplay.util

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.app.ActivityManager
import android.content.Context
import android.os.Process

/**
 * StopEmulationActivity - A "Killer" activity that runs in a separate process.
 * Its sole purpose is to terminate the main application process to escape hard hangs.
 */
class StopEmulationActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        try {
            Log.e("StopEmulation", "STOP SHORTCUT TRIGGERED - Initiating process termination")
            
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val runningProcesses = am.runningAppProcesses
            val mainPackageName = packageName
            
            if (runningProcesses != null) {
                for (procInfo in runningProcesses) {
                    // Find the main process (not the :stop_helper process)
                    if (procInfo.processName == mainPackageName) {
                        Log.e("StopEmulation", "Killing main process (PID: ${procInfo.pid})")
                        Process.killProcess(procInfo.pid)
                    }
                }
            }
            
            // Also try to finish any lingering activities in this task if we were launched into the same task
            finishAffinity()
            
        } catch (e: Exception) {
            Log.e("StopEmulation", "Failed to terminate processes", e)
        } finally {
            // Self-terminate after killing the main process
            finish()
            Process.killProcess(Process.myPid())
        }
    }
}
