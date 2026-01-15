package com.retroplayarch.browser.retroplay

import android.app.AlertDialog
import android.content.Context
import android.os.Environment
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView
import java.io.File
import java.util.Arrays

class DirectoryPickerDialog(private val context: Context, initialPath: String?, private val onDirectorySelected: (File) -> Unit) {

    private var currentDir: File

    init {
        var startDir = Environment.getExternalStorageDirectory()
        if (initialPath != null) {
            val f = File(initialPath)
            if (f.exists() && f.isDirectory) {
                startDir = f
            }
        }
        currentDir = startDir
    }

    private var subDirs:  MutableList<String> = mutableListOf()
    private lateinit var adapter: ArrayAdapter<String>
    private lateinit var pathTextView: TextView


    
    fun showDialog(title: String = "Select Directory") {
         // clean start
         if (!currentDir.exists()) currentDir = Environment.getExternalStorageDirectory()

         createDialog(title)
    }
    
    private fun createDialog(title: String) {
        prepareDirectoryList()
        
        // Layout Setup
        val layout = android.widget.LinearLayout(context)
        layout.orientation = android.widget.LinearLayout.VERTICAL
        layout.setBackgroundColor(0xFF121212.toInt()) // Force Dark
        
        // Nav Header
        val navLayout = android.widget.LinearLayout(context)
        navLayout.orientation = android.widget.LinearLayout.HORIZONTAL
        navLayout.setPadding(10, 10, 10, 10)
        navLayout.setBackgroundColor(0xFF333333.toInt())

        val btnUp = android.widget.Button(context)
        btnUp.text = "UP"
        btnUp.setOnClickListener {
             currentDir.parentFile?.let { currentDir = it }
             // Logic update: prepare list immediately
             pathTextView.text = currentDir.absolutePath
             prepareDirectoryList()
             adapter.notifyDataSetChanged()
        }
        navLayout.addView(btnUp)
        
        pathTextView = TextView(context)
        pathTextView.text = currentDir.absolutePath
        pathTextView.setPadding(20, 20, 20, 20)
        pathTextView.setTextColor(0xFFFFFFFF.toInt())
        val params = android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f)
        pathTextView.layoutParams = params
        navLayout.addView(pathTextView)
        
        layout.addView(navLayout)
        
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
        
        // Custom Adapter
        adapter = object : ArrayAdapter<String>(context, android.R.layout.simple_list_item_1, subDirs) {
            override fun getView(position: Int, convertView: android.view.View?, parent: android.view.ViewGroup): android.view.View {
                val view = super.getView(position, convertView, parent) as TextView
                view.setTextColor(0xFFFFFFFF.toInt())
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
        buttonsLayout.setBackgroundColor(0xFF202020.toInt()) // Slightly lighter than bg
        
        val btnCancel = android.widget.Button(context)
        btnCancel.text = "CANCEL"
        btnCancel.setTextColor(0xFFFFFFFF.toInt())
        btnCancel.setBackgroundColor(0x00000000) // Transparent
        
        val btnSelect = android.widget.Button(context)
        btnSelect.text = "SELECT"
        btnSelect.setTextColor(0xFFFFFFFF.toInt())
        btnSelect.setBackgroundColor(0x00000000) // Transparent
        
        buttonsLayout.addView(btnCancel)
        buttonsLayout.addView(btnSelect)
        layout.addView(buttonsLayout)
        
        // Use a Dark Theme Wrapper for the builder
        val darkContext = android.view.ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault_Dialog) 
        val builder = AlertDialog.Builder(darkContext)
        builder.setTitle(title)
        builder.setView(layout)
        
        val dialog = builder.create()
        
        btnCancel.setOnClickListener {
            dialog.dismiss()
        }
        
        btnSelect.setOnClickListener {
            onDirectorySelected(currentDir)
            dialog.dismiss()
        }
        
        listView.setOnItemClickListener { _, _, position, _ ->
             val selected = subDirs[position]
             if (selected == "..") {
                 currentDir.parentFile?.let { currentDir = it }
             } else {
                 val f = File(currentDir, selected)
                 // Only navigate if directory (should be filtered anyway)
                 if (f.isDirectory) {
                    currentDir = f
                 }
             }
             
             pathTextView.text = currentDir.absolutePath
             prepareDirectoryList()
             adapter.notifyDataSetChanged()
        }
        
        dialog.show()
    }

    private fun prepareDirectoryList() {
        subDirs.clear()
        
        // Add parent option if not root (simplified check)
        if (currentDir.parentFile != null) {
            subDirs.add("..")
        }

        try {
            val fileList = currentDir.listFiles()
            if (fileList != null) {
                Arrays.sort(fileList) { f1, f2 -> f1.name.compareTo(f2.name, ignoreCase = true) }
                for (file in fileList) {
                    if (file.isDirectory && !file.isHidden) {
                        subDirs.add(file.name)
                    }
                }
            }
        } catch (e: Exception) {
            // Permission error or other
        }
    }
}
