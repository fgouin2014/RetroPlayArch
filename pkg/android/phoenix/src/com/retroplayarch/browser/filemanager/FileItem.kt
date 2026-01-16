package com.retroplayarch.browser.filemanager

import java.io.File

data class FileItem(
    val file: File,
    val isDirectory: Boolean,
    val name: String,
    val date: Long,
    val size: Long,
    var isSelected: Boolean = false // Mutable state for selection
)
