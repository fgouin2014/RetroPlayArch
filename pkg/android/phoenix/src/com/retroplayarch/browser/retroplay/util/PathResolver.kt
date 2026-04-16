package com.retroplayarch.browser.retroplay.util

import android.net.Uri
import android.os.Environment
import android.util.Log
import java.io.File

/**
 * PathResolver - Safely translates between Android Content URIs and physical filesystem paths.
 * Critical for multi-process stability where FileProvider is used for security.
 */
object PathResolver {

    private const val TAG = "PathResolver"

    /**
     * Resolves a path string that might be a local path or a content URI.
     * Aligned with RetroPlayArch's file_paths.xml mappings.
     */
    fun resolve(path: String): String {
        if (!path.startsWith("content://")) {
            return path.replace("\\", "/")
        }

        return try {
            val uri = Uri.parse(path)
            val segments = uri.pathSegments
            
            if (segments.isEmpty()) return path

            // Mapping from file_paths.xml
            // <external-path name="external_storage" path="." /> -> /storage/emulated/0
            // <root-path name="root" path="." /> -> /
            
            val storageRoot = Environment.getExternalStorageDirectory().absolutePath
            val resolved = when (segments[0]) {
                "external_storage", "external_files" -> {
                    val subPath = segments.drop(1).joinToString("/")
                    File(storageRoot, subPath).absolutePath
                }
                "root" -> {
                    "/" + segments.drop(1).joinToString("/")
                }
                else -> {
                    Log.w(TAG, "Unknown URI segment: ${segments[0]}")
                    path
                }
            }

            val finalPath = resolved.replace("\\", "/")
            Log.d(TAG, "Resolved content URI: $path -> $finalPath")
            finalPath
        } catch (e: Exception) {
            Log.e(TAG, "Failed to resolve content URI: $path", e)
            path
        }
    }
}
