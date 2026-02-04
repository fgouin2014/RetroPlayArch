package com.retroplayarch.browser.retroplay

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.retroplayarch.databinding.ActivityPhoenixSettingsBinding
import com.retroplayarch.R
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.lifecycleScope

class PhoenixSettingsActivity : AppCompatActivity() {
    
    private lateinit var binding: ActivityPhoenixSettingsBinding
    private var repairJob: kotlinx.coroutines.Job? = null
    
    override fun onCreate(savedInstanceState: Bundle?) {
        applyTheme()
        super.onCreate(savedInstanceState)
        binding = ActivityPhoenixSettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        setupListeners()
        updateStatusTexts()
        updateThemeStatus()
    }

    private val PREFS_NAME = "RetroPlayPrefs"
    private val KEY_THEME = "selected_theme"

    private fun applyTheme() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val theme = prefs.getString(KEY_THEME, "red")
        when (theme) {
            "amber" -> setTheme(R.style.Theme_KITT_Amber)
            "green" -> setTheme(R.style.Theme_KITT_Matrix)
            "gray" -> setTheme(R.style.Theme_KITT_Grayscale)
            else -> setTheme(R.style.Theme_KITT)
        }
    }
    
    private fun setupListeners() {
        binding.backButton.setOnClickListener {
            finish()
        }
        
        // --- GENERAL ---
        binding.coresCard.setOnClickListener {
            startActivity(Intent(this, CoreManagerActivity::class.java))
        }

        binding.scanCard.setOnClickListener {
            showScanDialog()
        }

        binding.fixPlaylistsCard.setOnClickListener {
            showRepairDialog()
        }
        
        // --- INTERFACE ---
        binding.themeCard.setOnClickListener {
            showThemeDialog()
        }
        
        // --- SYSTEM & UPDATES ---
        binding.onlineUpdaterCard.setOnClickListener {
            startActivity(Intent(this, OnlineUpdaterActivity::class.java))
        }

        binding.advancedCard.setOnClickListener {
            startActivity(Intent(this, com.retroplayarch.browser.mainmenu.MainMenuActivity::class.java))
        }

        binding.fileManagerCard.setOnClickListener {
            startActivity(Intent(this, com.retroplayarch.browser.filemanager.FileManagerActivity::class.java))
        }
        
        // --- TROUBLESHOOTING ---
        binding.dumpConfigCard.setOnClickListener {
            val result = com.retroplayarch.browser.preferences.util.UserPreferences.dumpConfigToExternal(this)
            android.app.AlertDialog.Builder(this)
                .setTitle("Config Dump")
                .setMessage(result)
                .setPositiveButton("OK", null)
                .show()
        }
    }
    
    private fun updateStatusTexts() {
        lifecycleScope.launch {
            val installedCores = withContext(Dispatchers.IO) {
                CoreDownloader.getInstalledCores(this@PhoenixSettingsActivity)
            }
            if (installedCores.isNotEmpty()) {
                binding.coresStatus.text = "${installedCores.size} cores installed"
            } else {
                binding.coresStatus.text = "Download & update emulator cores"
            }
        }
    }

    private fun updateThemeStatus() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val theme = prefs.getString(KEY_THEME, "red")
        val label = when (theme) {
            "amber" -> "K.A.R.R. (Amber)"
            "green" -> "Matrix (Green)"
            "gray" -> "GLaDOS (Monochrome)"
            else -> "K.I.T.T. (Red)"
        }
        binding.themeStatus.text = "Current: $label"
    }

    private fun showThemeDialog() {
        val themes = arrayOf("K.I.T.T. (Red)", "K.A.R.R. (Amber)", "Matrix (Green)", "GLaDOS (Monochrome)")
        val values = arrayOf("red", "amber", "green", "gray")
        
        android.app.AlertDialog.Builder(this)
            .setTitle("Select Interface Theme")
            .setItems(themes) { _, which ->
                val selectedValue = values[which]
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putString(KEY_THEME, selectedValue)
                    .apply()
                
                // Sync with RetroArch Ozone Theme (GLUI supports this!)
                syncRetroArchTheme(selectedValue)
                
                // Restart to apply
                recreate()
            }
            .show()
    }

    private fun syncRetroArchTheme(themeValue: String) {
        val ozoneThemeId = when (themeValue) {
            "red" -> "13"    // Vaughn (Red/Dark)
            "amber" -> "3"   // Gruvbox Dark (Amber/Brown)
            "green" -> "21"  // User corrected: 20 was wrong, 21 works (matches GLUI dump)
            "gray" -> "2"    // Nord (Blue/Gray/White)
            else -> "0"      // Basic White
        }

        // Mapping for GLUI (MaterialUI) as fallback or if user uses GLUI
        val materialuiThemeId = when (themeValue) {
            // IDs based on RetroArch materialui.c enum order:
            // 0=Blue, 1=BlueGrey, 2=DarkBlue, 3=Green, 4=Red, 5=Yellow, ...
            // 10=Nord, 11=GruvboxDark, ... 21=HackingTheKernel
            "red" -> "19"    // Cutie Red
            "amber" -> "11"  // Gruvbox Dark
            "green" -> "21"  // Hacking The Kernel
            "gray" -> "10"   // Nord
            else -> "0"      // Blue
        }

        try {
            val configPath = com.retroplayarch.browser.preferences.util.UserPreferences.getDefaultConfigPath(this)
            val configFile = java.io.File(configPath)
            
            if (configFile.exists()) {
                val lines = configFile.readLines().toMutableList()
                
                var replacedOzone = false
                var replacedGlui = false
                
                val newOzoneLine = "ozone_menu_color_theme = \"$ozoneThemeId\""
                val newGluiLine = "materialui_menu_color_theme = \"$materialuiThemeId\""

                for (i in lines.indices) {
                    val line = lines[i].trim()
                    if (line.startsWith("ozone_menu_color_theme =")) {
                        lines[i] = newOzoneLine
                        replacedOzone = true
                    } else if (line.startsWith("materialui_menu_color_theme =")) {
                        lines[i] = newGluiLine
                        replacedGlui = true
                    }
                }
                
                if (!replacedOzone) lines.add(newOzoneLine)
                if (!replacedGlui) lines.add(newGluiLine)
                
                configFile.writeText(lines.joinToString("\n"))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onResume() {
        super.onResume()
        updateStatusTexts()
    }

    // --- Library Scanning ---

    private fun showScanDialog() {
        val defaultPath = "/storage/emulated/0/GameLibrary-Data/roms"
        val prefs = getSharedPreferences("retroplay", android.content.Context.MODE_PRIVATE)
        val lastPath = prefs.getString("last_scan_path", defaultPath) ?: defaultPath

        // Use Custom Directory Picker
        val picker = DirectoryPickerDialog(this, lastPath) { selectedFile ->
            // Save selection
            prefs.edit().putString("last_scan_path", selectedFile.absolutePath).apply()
            // Start Scan
            startLibraryScan(selectedFile)
        }
        
        picker.showDialog()
    }

    private fun startLibraryScan(rootDir: File) {
        val progressDialog = android.app.ProgressDialog(this)
        progressDialog.setTitle("Scanning Library")
        progressDialog.setMessage("Analyzing files...")
        progressDialog.setCancelable(false)
        progressDialog.show()

        lifecycleScope.launch(Dispatchers.IO) {
            // Callback for updates
            val updateCallback: (String) -> Unit = { status ->
                runOnUiThread { progressDialog.setMessage(status) }
            }

            // Run Scan
            val result = PlaylistScanner.scanDirectory(this@PhoenixSettingsActivity, rootDir, updateCallback)
            
            // Show result on UI Thread
            runOnUiThread {
                progressDialog.dismiss()
                
                // Show result
                val sb = StringBuilder()
                sb.append("Scan Complete!\n\n")
                sb.append("Total Games Identified: ${result.totalGames}\n")
                sb.append("New Games Added: ${result.newGames}\n")
                sb.append("Playlists Created/Updated: ${result.updatedPlaylists}\n")
                
                val hasIssues = result.errors.isNotEmpty() || result.skippedFiles.isNotEmpty()
                
                if (hasIssues) {
                    sb.append("\nIssues Found: ${result.errors.size + result.skippedFiles.size}\n")
                    sb.append("Tap DETAILS to see log.")
                }

                val builder = android.app.AlertDialog.Builder(this@PhoenixSettingsActivity)
                    .setTitle("Scan Results")
                    .setMessage(sb.toString())
                    .setPositiveButton("OK", null)
                
                if (hasIssues) {
                    builder.setNeutralButton("DETAILS") { _, _ ->
                         val allLogs = result.errors + result.skippedFiles
                         showDetailsDialog("Scan Logs", allLogs)
                    }
                }
                    
                builder.show()
            }
        }
    }

    private fun showDetailsDialog(title: String, logs: List<String>) {
        val scrollView = android.widget.ScrollView(this)
        val textView = android.widget.TextView(this)
        textView.text = logs.joinToString("\n")
        textView.setPadding(30, 20, 30, 20)
        textView.textSize = 12f
        scrollView.addView(textView)
        
        android.app.AlertDialog.Builder(this)
            .setTitle(title)
            .setView(scrollView)
            .setPositiveButton("Close", null)
            .show()
    }

    private fun showRepairDialog() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val lastRomsDir = prefs.getString("last_scan_path", "/storage/emulated/0/retroplayarch/roms") ?: ""

        DirectoryPickerDialog(this, lastRomsDir) { selectedFile ->
            // Save selection
            prefs.edit().putString("last_scan_path", selectedFile.absolutePath).apply()
            
            // Start Async Repair
            val progressDialog = android.app.ProgressDialog(this)
            progressDialog.setTitle("Réparation des Playlists")
            progressDialog.setMessage("Démarrage...")
            progressDialog.setCancelable(false)
            progressDialog.setButton(android.content.DialogInterface.BUTTON_NEGATIVE, "Annuler") { _, _ ->
                repairJob?.cancel()
            }
            progressDialog.show()

            repairJob = lifecycleScope.launch {
                try {
                    val (fixed, total) = PlaylistManager.fixPathsBase(this@PhoenixSettingsActivity, selectedFile) { status ->
                        runOnUiThread { progressDialog.setMessage(status) }
                    }

                    progressDialog.dismiss()
                    
                    if (fixed > 0) {
                        Toast.makeText(this@PhoenixSettingsActivity, "Succès: $fixed/$total jeux réparés !", Toast.LENGTH_LONG).show()
                    } else if (total > 0) {
                        Toast.makeText(this@PhoenixSettingsActivity, "Tous les jeux ($total) sont déjà valides.", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(this@PhoenixSettingsActivity, "Aucun jeu trouvé.", Toast.LENGTH_LONG).show()
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    progressDialog.dismiss()
                    Toast.makeText(this@PhoenixSettingsActivity, "Action annulée.", Toast.LENGTH_SHORT).show()
                } finally {
                    repairJob = null
                }
            }
        }.showDialog("Sélectionner votre répertoire {roms}")
    }
}
