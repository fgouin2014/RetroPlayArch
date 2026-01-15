package com.retroplayarch.browser.retroplay

import android.app.AlertDialog
import android.content.Context
import android.os.Environment
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView
import java.io.File
import java.util.Arrays

class FilePickerDialog(
    private val context: Context, 
    private val initialPath: String?, 
    private val extensionFilter: String = ".cht",
    private val onFileSelected: (File) -> Unit
) {

    private var currentDir: File
    private var fileListItems: MutableList<String> = mutableListOf()
    private lateinit var adapter: ArrayAdapter<String>
    private lateinit var pathTextView: TextView

    init {
        var startDir = Environment.getExternalStorageDirectory()
        // Try to respect initial path if valid
        if (initialPath != null) {
            val f = File(initialPath)
            if (f.exists()) {
                startDir = if (f.isDirectory) f else f.parentFile
            }
        }
        currentDir = startDir
    }

    fun showDialog() {
         if (!currentDir.exists()) currentDir = Environment.getExternalStorageDirectory()
         createDialog()
    }
    
    private fun createDialog() {
        prepareFileList()
        
        // Layout Setup
        val layout = android.widget.LinearLayout(context)
        layout.orientation = android.widget.LinearLayout.VERTICAL
        layout.setBackgroundColor(0xFF121212.toInt()) // FORCE DARK BACKGROUND
        
        // Navigation Bar (Horizontal)
        val navLayout = android.widget.LinearLayout(context)
        navLayout.orientation = android.widget.LinearLayout.HORIZONTAL
        navLayout.setPadding(10, 10, 10, 10)
        navLayout.setBackgroundColor(0xFF333333.toInt())
        
        // Up Button
        val btnUp = android.widget.Button(context)
        btnUp.text = "UP"
        btnUp.setOnClickListener {
             currentDir.parentFile?.let { 
                 currentDir = it 
                 refreshList()
             }
        }
        navLayout.addView(btnUp)

        // Path Header
        pathTextView = TextView(context)
        pathTextView.text = currentDir.absolutePath
        pathTextView.setPadding(20, 20, 20, 20)
        pathTextView.setTextColor(0xFFFFFFFF.toInt())
        // layoutParams weight 1
        val params = android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f)
        pathTextView.layoutParams = params
        navLayout.addView(pathTextView)
        
        layout.addView(navLayout)
        
        // List
        val listView = ListView(context)
        listView.setBackgroundColor(0xFF121212.toInt()) // Force Dark Background
        listView.cacheColorHint = 0
        listView.divider = android.graphics.drawable.ColorDrawable(0xFF333333.toInt())
        listView.dividerHeight = 1
        
        // Ensure ListView takes available space but leaves room for buttons
        val listParams = android.widget.LinearLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT, 
            0, 
            1.0f
        )
        listView.layoutParams = listParams
        
        // Custom Adapter to ensure Text Color is visible
        adapter = object : ArrayAdapter<String>(context, android.R.layout.simple_list_item_1, fileListItems) {
            override fun getView(position: Int, convertView: android.view.View?, parent: android.view.ViewGroup): android.view.View {
                val view = super.getView(position, convertView, parent) as TextView
                view.setTextColor(0xFFFFFFFF.toInt()) // FORCE WHITE TEXT
                return view
            }
        }
        
        listView.adapter = adapter
        layout.addView(listView)
        
        // Action Buttons Layout
        val buttonsLayout = android.widget.LinearLayout(context)
        buttonsLayout.orientation = android.widget.LinearLayout.HORIZONTAL
        buttonsLayout.gravity = android.view.Gravity.END
        buttonsLayout.setPadding(16, 16, 16, 16)
        buttonsLayout.setBackgroundColor(0xFF202020.toInt()) 
        
        val btnCancel = android.widget.Button(context)
        btnCancel.text = "CANCEL"
        btnCancel.setTextColor(0xFFFFFFFF.toInt())
        btnCancel.setBackgroundColor(0x00000000) // Transparent
        
        buttonsLayout.addView(btnCancel)
        layout.addView(buttonsLayout)
        
        // Use a Dark Theme Wrapper for the builder
        val darkContext = android.view.ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault_Dialog) // Or AppCompat Dialog
        val builder = AlertDialog.Builder(darkContext)
        builder.setTitle("Select File")
        builder.setView(layout)
        
        val dialog = builder.create()
        
        btnCancel.setOnClickListener {
            dialog.dismiss()
        }
        
        listView.setOnItemClickListener { _, _, position, _ ->
             val selectedName = fileListItems[position]
             
             if (selectedName == "..") {
                 // Go Up
                 currentDir.parentFile?.let { 
                     currentDir = it 
                     refreshList()
                 }
             } else {
                 // Remove trailing slash for dir check logic
                 val cleanName = if (selectedName.endsWith("/")) selectedName.dropLast(1) else selectedName
                 val selectedFile = File(currentDir, cleanName)
                 
                 if (selectedFile.isDirectory) {
                     // Enter Directory
                     currentDir = selectedFile
                     refreshList()
                 } else {
                     // Select File
                     onFileSelected(selectedFile)
                     dialog.dismiss()
                 }
             }
        }
        
        dialog.show()
    }
    
    private fun refreshList() {
        pathTextView.text = currentDir.absolutePath
        prepareFileList()
        adapter.notifyDataSetChanged()
    }

    private fun prepareFileList() {
        fileListItems.clear()
        
        // Parent Option
        if (currentDir.parentFile != null) {
            fileListItems.add("..")
        }

        try {
            val files = currentDir.listFiles()
            if (files != null) {
                // Sort: Directories first, then Files
                Arrays.sort(files) { f1, f2 -> 
                    if (f1.isDirectory && !f2.isDirectory) -1 
                    else if (!f1.isDirectory && f2.isDirectory) 1 
                    else f1.name.compareTo(f2.name, ignoreCase = true)
                }

                for (file in files) {
                    if (file.isHidden) continue
                    
                    if (file.isDirectory) {
                        fileListItems.add(file.name + "/") // Visual indicator for dir
                    } else if (file.name.endsWith(extensionFilter, ignoreCase = true)) {
                        fileListItems.add(file.name)
                    }
                }
            }
        } catch (e: Exception) {
            // Permission ignored
        }
    }
}
