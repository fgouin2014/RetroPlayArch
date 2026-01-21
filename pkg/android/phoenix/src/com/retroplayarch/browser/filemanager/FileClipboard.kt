package com.retroplayarch.browser.filemanager

import java.io.File

object FileClipboard {
    
    enum class Operation {
        COPY, CUT
    }
    
    private var files: List<File> = emptyList()
    private var operation: Operation = Operation.COPY
    
    fun copy(fileList: List<File>) {
        files = fileList
        operation = Operation.COPY
    }
    
    fun cut(fileList: List<File>) {
        files = fileList
        operation = Operation.CUT
    }
    
    fun getFiles(): List<File> = files
    
    fun getOperation(): Operation = operation
    
    fun hasContent(): Boolean = files.isNotEmpty()
    
    fun clear() {
        files = emptyList()
    }
}
