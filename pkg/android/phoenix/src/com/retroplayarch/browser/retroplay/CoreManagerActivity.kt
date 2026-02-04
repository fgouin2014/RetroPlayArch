package com.retroplayarch.browser.retroplay

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.google.android.material.tabs.TabLayoutMediator
import com.retroplayarch.R
import com.retroplayarch.databinding.ActivityCoreManagerBinding
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class CoreManagerActivity : AppCompatActivity() {
    
    private lateinit var binding: ActivityCoreManagerBinding
    private lateinit var pagerAdapter: CorePagerAdapter
    
    private val PREFS_NAME = "RetroPlayPrefs"
    private val KEY_THEME = "selected_theme"

    // Selection Context
    private var isSelectionMode = false
    private var selectionSystemName: String? = null
    private var selectionPlaylistName: String? = null
    private var selectionGamePath: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        applyTheme()
        super.onCreate(savedInstanceState)
        binding = ActivityCoreManagerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        setupUI()
        handleSelectionIntent()
    }
    
    private fun handleSelectionIntent() {
        selectionSystemName = intent.getStringExtra("EXTRA_SYSTEM_NAME")
        selectionPlaylistName = intent.getStringExtra("EXTRA_PLAYLIST_NAME") ?: selectionSystemName
        selectionGamePath = intent.getStringExtra("EXTRA_GAME_PATH")
        
        if (selectionSystemName != null) {
            isSelectionMode = true
            binding.selectionOptionsContainer.visibility = View.VISIBLE
            binding.textSystemSubtitle.visibility = View.VISIBLE
            binding.textSystemSubtitle.text = "Select core for: $selectionSystemName"
            
            // If no game path, hide game-specific checkbox
            if (selectionGamePath.isNullOrEmpty()) {
                binding.checkboxSaveForGame.visibility = View.GONE
            }
        }
    }
    
    private fun setupUI() {
        binding.header.findViewById<View>(R.id.back_button).setOnClickListener {
            finish()
        }
        
        // Setup ViewPager and Tabs
        pagerAdapter = CorePagerAdapter(this)
        binding.viewPager.adapter = pagerAdapter
        
        TabLayoutMediator(binding.tabLayout, binding.viewPager) { tab, position ->
            tab.text = when(position) {
                0 -> "Recommended"
                1 -> "Consoles"
                2 -> "Handhelds"
                3 -> "Arcade"
                4 -> "Engines"
                5 -> "Utilities"
                else -> "Tab $position"
            }
        }.attach()

        if (isSelectionMode) {
            binding.tabLayout.visibility = View.GONE
        }

        // Search Logic
        binding.btnClearSearch.setOnClickListener {
            binding.searchInput.text.clear()
        }

        binding.searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                binding.btnClearSearch.visibility = if (!s.isNullOrEmpty()) View.VISIBLE else View.GONE
                broadcastSearch(s.toString())
            }
        })
        
        // Initial State
        if (binding.searchInput.text.isNotEmpty()) {
            binding.btnClearSearch.visibility = View.VISIBLE
            broadcastSearch(binding.searchInput.text.toString())
        }
        
        setupFilterButton()
    }
    
    private var showLegacyCores = false
    private var currentFilterStatus = CoreListFragment.FilterStatus.ALL
    
    private fun setupFilterButton() {
        binding.btnFilter.setOnClickListener { view ->
            val popup = android.widget.PopupMenu(this, view)
            
            // Status Items
            val itemAll = popup.menu.add(0, 100, 0, "Show: All")
            val itemInstalled = popup.menu.add(0, 101, 0, "Show: Installed Only")
            val itemNotInstalled = popup.menu.add(0, 102, 0, "Show: Not Installed")
            
            // Checkable behavior (Note: popup menus might not show checks by default on all themes, but logic persists)
            itemAll.isCheckable = true
            itemInstalled.isCheckable = true
            itemNotInstalled.isCheckable = true
            
            when(currentFilterStatus) {
                CoreListFragment.FilterStatus.ALL -> itemAll.isChecked = true
                CoreListFragment.FilterStatus.INSTALLED -> itemInstalled.isChecked = true
                CoreListFragment.FilterStatus.NOT_INSTALLED -> itemNotInstalled.isChecked = true
            }

            // Legacy Toggle
            popup.menu.add(0, 200, 0, if (showLegacyCores) "Hide Legacy Cores" else "Show Legacy Cores")

            popup.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    100 -> {
                        currentFilterStatus = CoreListFragment.FilterStatus.ALL
                        broadcastFilterStatus(currentFilterStatus)
                        true
                    }
                    101 -> {
                        currentFilterStatus = CoreListFragment.FilterStatus.INSTALLED
                        broadcastFilterStatus(currentFilterStatus)
                        true
                    }
                    102 -> {
                        currentFilterStatus = CoreListFragment.FilterStatus.NOT_INSTALLED
                        broadcastFilterStatus(currentFilterStatus)
                        true
                    }
                    200 -> {
                        showLegacyCores = !showLegacyCores
                        broadcastLegacyToggle(showLegacyCores)
                        true
                    }
                    else -> false
                }
            }
            popup.show()
        }
    }
    
    private fun broadcastLegacyToggle(show: Boolean) {
        supportFragmentManager.fragments.forEach { fragment ->
            if (fragment is CoreListFragment && fragment.isAdded) {
                fragment.setLegacyVisibility(show)
            }
        }
    }
    
    private fun broadcastFilterStatus(status: CoreListFragment.FilterStatus) {
        supportFragmentManager.fragments.forEach { fragment ->
            if (fragment is CoreListFragment && fragment.isAdded) {
                fragment.setFilterStatus(status)
            }
        }
    }
    
    private fun broadcastSearch(query: String) {
        // Notify all active CoreListFragments
        supportFragmentManager.fragments.forEach { fragment ->
            if (fragment is CoreListFragment && fragment.isAdded) {
                fragment.applyFilter(query)
                // Also ensure selection callback is set (in case fragment was recreated)
                if (isSelectionMode) {
                    setupSelectionCallback(fragment)
                }
            }
        }
    }

    private fun setupSelectionCallback(fragment: CoreListFragment) {
        fragment.onCoreSelected = { selectedCore ->
            val coresDir = java.io.File(applicationInfo.dataDir, "cores")
            val absolutePath = java.io.File(coresDir, "${selectedCore.id}_libretro_android.so").absolutePath
            val coreName = selectedCore.displayName
            val systemName = selectionSystemName ?: ""

            // 1. App Preference
            val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
            prefs.edit().putString("DEFAULT_CORE_$systemName", absolutePath).apply()

            // 2. Persistence to LPL
            val plName = selectionPlaylistName ?: systemName
            
            lifecycleScope.launch {
                if (binding.checkboxSetDefaultSystem.isChecked) {
                    PlaylistManager.setPlaylistDefaultCore(this@CoreManagerActivity, plName, absolutePath, coreName)
                }

                if (binding.checkboxSaveForGame.isChecked && !selectionGamePath.isNullOrEmpty()) {
                    PlaylistManager.updateCoreForGame(this@CoreManagerActivity, plName, selectionGamePath!!, absolutePath, coreName)
                }

                android.widget.Toast.makeText(this@CoreManagerActivity, "Core selected: $coreName", android.widget.Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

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
    
    private inner class CorePagerAdapter(activity: AppCompatActivity) : FragmentStateAdapter(activity) {
        override fun getItemCount(): Int = if (isSelectionMode) 1 else 6

        override fun createFragment(position: Int): Fragment {
            if (isSelectionMode) {
                return CoreListFragment.newInstance(
                    CoreListFragment.Mode.CURATED,
                    systemFilter = selectionSystemName
                ).apply { setupSelectionCallback(this) }
            }
            
            return when (position) {
                0 -> CoreListFragment.newInstance(CoreListFragment.Mode.CURATED)
                1 -> CoreListFragment.newInstance(CoreListFragment.Mode.ADVANCED, CoreType.CONSOLE.name)
                2 -> CoreListFragment.newInstance(CoreListFragment.Mode.ADVANCED, CoreType.HANDHELD.name)
                3 -> CoreListFragment.newInstance(CoreListFragment.Mode.ADVANCED, CoreType.ARCADE.name)
                4 -> CoreListFragment.newInstance(CoreListFragment.Mode.ADVANCED, CoreType.ENGINE.name)
                5 -> CoreListFragment.newInstance(CoreListFragment.Mode.ADVANCED, CoreType.UTILITY.name)
                else -> throw IllegalStateException("Invalid position $position")
            }
        }
    }
}

