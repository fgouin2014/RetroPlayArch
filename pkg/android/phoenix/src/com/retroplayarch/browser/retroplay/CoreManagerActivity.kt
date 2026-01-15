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

class CoreManagerActivity : AppCompatActivity() {
    
    private lateinit var binding: ActivityCoreManagerBinding
    private lateinit var pagerAdapter: CorePagerAdapter
    
    private val PREFS_NAME = "RetroPlayPrefs"
    private val KEY_THEME = "selected_theme"

    override fun onCreate(savedInstanceState: Bundle?) {
        applyTheme()
        super.onCreate(savedInstanceState)
        binding = ActivityCoreManagerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        setupUI()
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
                1 -> "Emulators"
                2 -> "Engines"
                3 -> "Utilities"
                else -> "Tab $position"
            }
        }.attach()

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
    
    private fun setupFilterButton() {
        binding.btnFilter.setOnClickListener { view ->
            val popup = android.widget.PopupMenu(this, view)
            popup.menu.add(0, 1, 0, if (showLegacyCores) "Hide Legacy Cores" else "Show Legacy Cores")
            popup.setOnMenuItemClickListener { item ->
                if (item.itemId == 1) {
                    showLegacyCores = !showLegacyCores
                    broadcastLegacyToggle(showLegacyCores)
                    true
                } else {
                    false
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
    
    private fun broadcastSearch(query: String) {
        // Notify all active CoreListFragments
        supportFragmentManager.fragments.forEach { fragment ->
            if (fragment is CoreListFragment && fragment.isAdded) {
                fragment.applyFilter(query)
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
        override fun getItemCount(): Int = 4

        override fun createFragment(position: Int): Fragment {
            return when (position) {
                0 -> CoreListFragment.newInstance(CoreListFragment.Mode.CURATED)
                1 -> CoreListFragment.newInstance(CoreListFragment.Mode.ADVANCED, "Emulator")
                2 -> CoreListFragment.newInstance(CoreListFragment.Mode.ADVANCED, "Game engine")
                3 -> CoreListFragment.newInstance(CoreListFragment.Mode.ADVANCED, "Utility")
                else -> throw IllegalStateException("Invalid position $position")
            }
        }
    }
}

