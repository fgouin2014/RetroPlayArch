package com.retroplayarch.browser.filemanager

import java.io.File

object FileClipboard {
    enum class Operation {
        COPY, CUT, NONE
    }

    private var sourceFiles: List<File> = emptyList()
    private var operation: Operation = Operation.NONE

    fun copy(files: List<File>) {
        sourceFiles = files
        operation = Operation.COPY
    }

    fun cut(files: List<File>) {
        sourceFiles = files
        operation = Operation.CUT
    }

    fun clear() {
        sourceFiles = emptyList()
        operation = Operation.NONE
    }

    fun hasContent(): Boolean = sourceFiles.isNotEmpty()
    
    fun getFiles(): List<File> = sourceFiles
    
    fun getOperation(): Operation = operation
}
