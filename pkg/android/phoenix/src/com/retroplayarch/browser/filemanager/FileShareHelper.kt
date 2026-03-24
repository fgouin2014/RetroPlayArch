package com.retroplayarch.browser.filemanager

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

object FileShareHelper {

    fun shareFile(context: Context, file: File) {
        try {
            val uri = getUriForFile(context, file)
            val mimeType = getMimeType(file)
            
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            
            val chooser = Intent.createChooser(intent, "Share")
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(context, "Cannot share file: ${e.message}", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }

    fun openFile(context: Context, file: File) {
        try {
            val uri = getUriForFile(context, file)
            val mimeType = getMimeType(file)
            
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            
            val chooser = Intent.createChooser(intent, "Open With")
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(context, "Cannot open file: ${e.message}", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }

    fun editFile(context: Context, file: File) {
        try {
            val uri = getUriForFile(context, file)
            val mimeType = getMimeType(file)
            
            val intent = Intent(Intent.ACTION_EDIT).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            
            val chooser = Intent.createChooser(intent, "Edit With")
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(context, "Cannot edit file: ${e.message}", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }

    private fun getMimeType(file: File): String {
        val extension = file.extension.lowercase()
        return when (extension) {
            "txt", "log", "cfg", "ini", "xml", "json" -> "text/plain"
            "png", "jpg", "jpeg", "gif", "webp" -> "image/*"
            "mp4", "mkv", "avi" -> "video/*"
            "mp3", "wav", "ogg" -> "audio/*"
            "zip", "7z", "rar" -> "application/zip"
            else -> "*/*"
        }
    }

    private fun getUriForFile(context: Context, file: File): android.net.Uri {
        // Use BuildConfig.APPLICATION_ID to ensure precise match with Manifest
        val authority = "${com.retroplayarch.BuildConfig.APPLICATION_ID}.fileprovider"
        return FileProvider.getUriForFile(context, authority, file)
    }
}
