package com.retroplayarch.browser.filemanager

import android.os.Bundle
import android.os.Environment
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import com.retroplayarch.R
import java.io.File

class FileManagerActivity : AppCompatActivity() {

    private lateinit var tabLayout: TabLayout
    private lateinit var recycler: RecyclerView
    private lateinit var textPath: TextView
    private lateinit var btnUp: ImageButton
    private lateinit var btnPaste: ImageButton
    private lateinit var layoutSelection: LinearLayout
    private lateinit var btnCopy: ImageButton
    private lateinit var btnCut: ImageButton
    private lateinit var btnDelete: ImageButton
    private lateinit var btnView: ImageButton
    private lateinit var btnEdit: ImageButton

    private lateinit var adapter: FileAdapter
    
    // State
    private lateinit var rootInternal: File
    private lateinit var rootExternal: File
    
    private var currentPathInternal: File? = null
    private var currentPathExternal: File? = null
    
    private val currentPath: File
        get() = if (tabLayout.selectedTabPosition == 0) currentPathInternal!! else currentPathExternal!!

    private val currentRoot: File
        get() = if (tabLayout.selectedTabPosition == 0) rootInternal else rootExternal

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_file_manager)
        
        // Init Roots
        rootInternal = File(applicationInfo.dataDir)
        rootExternal = Environment.getExternalStorageDirectory()
        
        currentPathInternal = rootInternal
        currentPathExternal = rootExternal

        // Views
        tabLayout = findViewById(R.id.tab_layout)
        recycler = findViewById(R.id.recycler_files)
        textPath = findViewById(R.id.text_path)
        btnUp = findViewById(R.id.btn_up)
        btnPaste = findViewById(R.id.btn_paste)
        layoutSelection = findViewById(R.id.selection_actions)
        btnCopy = findViewById(R.id.btn_copy)
        btnCut = findViewById(R.id.btn_cut)
        btnDelete = findViewById(R.id.btn_delete)
        btnView = findViewById(R.id.btn_view)
        btnEdit = findViewById(R.id.btn_edit)
        
        // Toolbar
        setSupportActionBar(findViewById(R.id.toolbar))
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setHomeButtonEnabled(true)
        findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar).setNavigationOnClickListener { onBackPressed() }

        // Adapter
        adapter = FileAdapter(
            items = mutableListOf(),
            onItemClick = { item, position, view ->
                if (item.isDirectory) {
                    navigateTo(item.file)
                } else {
                    FileShareHelper.openFile(this, item.file)
                }
            },
            onItemLongClick = { item, pos ->
                adapter.enterSelectionMode(pos)
                updateUI()
            }
        )
        
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = adapter
        
        // Tabs
        tabLayout.addTab(tabLayout.newTab().setText("Internal"))
        tabLayout.addTab(tabLayout.newTab().setText("External"))
        
        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                adapter.exitSelectionMode()
                refreshList()
            }
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })
        
        // Navigation
        btnUp.setOnClickListener { navigateUp() }
        textPath.setOnClickListener { navigateUp() }
        
        // Clipboard Actions
        btnCopy.setOnClickListener {
            val selected = adapter.getSelectedFiles().map { it.file }
            FileClipboard.copy(selected)
            exitSelection()
            Toast.makeText(this, "Copied ${selected.size} items", Toast.LENGTH_SHORT).show()
        }
        
        btnCut.setOnClickListener {
            val selected = adapter.getSelectedFiles().map { it.file }
            FileClipboard.cut(selected)
            exitSelection()
            Toast.makeText(this, "Cut ${selected.size} items", Toast.LENGTH_SHORT).show()
        }
        
        btnDelete.setOnClickListener {
            val selected = adapter.getSelectedFiles().map { it.file }
            var count = 0
            selected.forEach { if (it.deleteRecursively()) count++ }
            Toast.makeText(this, "Deleted $count items", Toast.LENGTH_SHORT).show()
            exitSelection()
            refreshList()
        }
        
        btnPaste.setOnClickListener {
            performPaste()
        }

        btnView.setOnClickListener {
            val selected = adapter.getSelectedFiles()
            if (selected.size == 1) {
                FileShareHelper.openFile(this, selected[0].file)
            } else {
                Toast.makeText(this, "Select exactly 1 file to View", Toast.LENGTH_SHORT).show()
            }
        }

        btnEdit.setOnClickListener {
            val selected = adapter.getSelectedFiles()
            if (selected.size == 1) {
                FileShareHelper.editFile(this, selected[0].file)
            } else {
                Toast.makeText(this, "Select exactly 1 file to Edit", Toast.LENGTH_SHORT).show()
            }
        }
        
        refreshList()
    }
    
    private fun exitSelection() {
        adapter.exitSelectionMode()
        updateUI()
    }

    private fun updateUI() {
        // Selection Mode visibility
        if (adapter.isSelectionMode) {
             layoutSelection.visibility = View.VISIBLE
             supportActionBar?.title = "${adapter.getSelectedFiles().size} Selected"
        } else {
             layoutSelection.visibility = View.GONE
             supportActionBar?.title = "File Commander"
        }
        
        // Paste Button
        btnPaste.visibility = if (FileClipboard.hasContent() && !adapter.isSelectionMode) View.VISIBLE else View.GONE
        
        // Up Button
        val isRoot = currentPath.absolutePath == currentRoot.absolutePath
        btnUp.isEnabled = !isRoot
        btnUp.alpha = if (isRoot) 0.3f else 1.0f
        
        // Path
        textPath.text = currentPath.absolutePath.replace(rootInternal.parent, "")
    }

    private fun navigateTo(file: File) {
        if (tabLayout.selectedTabPosition == 0) {
            currentPathInternal = file
        } else {
            currentPathExternal = file
        }
        refreshList()
    }
    
    private fun navigateUp() {
        val parent = currentPath.parentFile
        if (parent != null && parent.absolutePath.startsWith(currentRoot.absolutePath)) {
             navigateTo(parent)
        } else if (currentPath.absolutePath != currentRoot.absolutePath && parent != null) {
            // Root lock
        }
    }

    private fun refreshList() {
        val files = currentPath.listFiles() ?: emptyArray()
        
        // Sort: Folders first, A-Z
        val items = files.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            .map { 
                FileItem(it, it.isDirectory, it.name, it.lastModified(), if (it.isDirectory) 0 else it.length()) 
            }
            
        adapter.updateData(items)
        updateUI()
        
        findViewById<TextView>(R.id.text_empty).visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
    }
    
    private fun performPaste() {
        val sources = FileClipboard.getFiles()
        val op = FileClipboard.getOperation()
        val dest = currentPath
        
        if (sources.isEmpty()) return
        
        var count = 0
        try {
            sources.forEach { src ->
                val target = File(dest, src.name)
                if (src.isDirectory) {
                    src.copyRecursively(target, overwrite = true)
                } else {
                    src.copyTo(target, overwrite = true)
                }
                
                if (op == FileClipboard.Operation.CUT) {
                    src.deleteRecursively()
                }
                count++
            }
            if (op == FileClipboard.Operation.CUT) {
                FileClipboard.clear()
            }
            Toast.makeText(this, "Pasted $count items", Toast.LENGTH_SHORT).show()
            refreshList()
        } catch (e: Exception) {
            Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onBackPressed() {
        if (adapter.isSelectionMode) {
            exitSelection()
        } else if (currentPath.absolutePath != currentRoot.absolutePath) {
            navigateUp()
        } else {
            super.onBackPressed()
        }
    }
}
