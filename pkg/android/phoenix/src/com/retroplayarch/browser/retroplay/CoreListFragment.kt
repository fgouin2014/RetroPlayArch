package com.retroplayarch.browser.retroplay

import android.app.AlertDialog
import android.app.ProgressDialog
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.retroplayarch.databinding.FragmentCoreListBinding
import kotlinx.coroutines.launch

class CoreListFragment : Fragment() {

    enum class Mode {
        CURATED,
        ADVANCED
    }

    enum class FilterStatus {
        ALL,
        INSTALLED,
        NOT_INSTALLED
    }

    private var _binding: FragmentCoreListBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: CoreListAdapter
    private var allCores: List<CoreInfo> = emptyList()
    private var mode: Mode = Mode.CURATED
    private var categoryFilter: String? = null
    private var systemFilter: String? = null
    private var showLegacyCores: Boolean = false
    private var filterStatus: FilterStatus = FilterStatus.ALL
    private var currentSearchQuery: String = ""
    
    var onCoreSelected: ((CoreInfo) -> Unit)? = null

    companion object {
        private const val ARG_MODE = "mode"
        private const val ARG_CATEGORY_FILTER = "category_filter"
        private const val ARG_SYSTEM_FILTER = "system_filter"

        fun newInstance(mode: Mode, categoryFilter: String? = null, systemFilter: String? = null): CoreListFragment {
            val fragment = CoreListFragment()
            val args = Bundle()
            args.putSerializable(ARG_MODE, mode)
            args.putString(ARG_CATEGORY_FILTER, categoryFilter)
            args.putString(ARG_SYSTEM_FILTER, systemFilter)
            fragment.arguments = args
            return fragment
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            mode = it.getSerializable(ARG_MODE) as Mode
            categoryFilter = it.getString(ARG_CATEGORY_FILTER)
            systemFilter = it.getString(ARG_SYSTEM_FILTER)
        }
        setHasOptionsMenu(true) // Enable menu for Legacy Toggle
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCoreListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Setup Legacy Toggle in a simpler way (e.g. checkbox in layout) or PopupMenu
        // Since Fragments don't own the toolbar easily in this architecture, let's add a FAB or Menu
        // For compliance with "Menu: Add Show Legacy Cores checkbox item", we'll check if we can add to existing menu.
        // Assuming Activity has a search view, we might need a popup.
        
        // For this task, let's add a "Filter" button to the header or use the overflow menu if available.
        // Let's rely on onCreateOptionsMenu... but wait, let's add a programmatic approach to the layout or Activity.
        // Simplified: Add a "Filter" icon to the layout? 
        // Or better: CoreManagerActivity can provide the menu.
        // Let's implement options menu here.


        adapter = CoreListAdapter(
            onDownloadClick = { downloadCore(it) },
            onUpdateClick = { downloadCore(it) },
            onDeleteClick = { deleteCore(it) },
            onSelectionClick = { onCoreSelected?.invoke(it) }
        )

        binding.coresRecycler.layoutManager = LinearLayoutManager(context)
        binding.coresRecycler.adapter = adapter

        loadCores()
    }

    fun applyFilter(query: String) {
        currentSearchQuery = query
        
        // 1. Filter by Mode/Category first
        val baseFiltered = if (mode == Mode.CURATED) {
            if (systemFilter != null) {
                val suggestedIds = CoreMapping.getCoresForConsole(systemFilter!!).toSet()
                allCores.filter { suggestedIds.contains(it.id) }
            } else {
                allCores
            }
        } else {
             allCores.filter { core ->
                 // Legacy Filter
                 if (core.isLegacy && !showLegacyCores) return@filter false
                 
                 // Status Filter
                 when (filterStatus) {
                     FilterStatus.INSTALLED -> if (!core.installed) return@filter false
                     FilterStatus.NOT_INSTALLED -> if (core.installed) return@filter false
                     FilterStatus.ALL -> {}
                 }
                 
                 // Category Filter
                 if (categoryFilter != null) {
                     core.type.name == categoryFilter
                 } else {
                     true
                 }
             }
        }

        // 2. Filter by Search Query
        val finalFiltered = if (query.isEmpty()) {
            baseFiltered
        } else {
            baseFiltered.filter { core ->
                core.displayName.contains(query, ignoreCase = true) ||
                core.description.contains(query, ignoreCase = true) ||
                core.systemName.contains(query, ignoreCase = true) ||
                core.manufacturer.contains(query, ignoreCase = true)
            }
        }
        
        // Always group cores (show headers) as per user request
        adapter.updateCores(finalFiltered, grouped = true)
        
        binding.emptyView.visibility = if (finalFiltered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun loadCores() {
        binding.loadingProgress.visibility = View.VISIBLE
        binding.statusText.visibility = View.VISIBLE
        binding.coresRecycler.visibility = View.GONE
        binding.statusText.text = if (mode == Mode.ADVANCED) 
            "Fetching extended core list (this may take a moment)..." 
        else 
            "Loading recommended cores..."

        viewLifecycleOwner.lifecycleScope.launch {
            val context = context ?: return@launch
            val cores = if (mode == Mode.ADVANCED) {
                CoreDownloader.getAdvancedCores(context) 
            } else {
                CoreDownloader.getAvailableCores(context)
            }

            // Detect installed status - this logic might be redundant if getAvailableCores detects it, 
            // but let's keep it safe or rely on CoreDownloader. 
            // CoreDownloader.getAvailableCores DOES set installed status.
            
            allCores = cores
            
            binding.loadingProgress.visibility = View.GONE
            binding.statusText.visibility = View.GONE
            binding.coresRecycler.visibility = View.VISIBLE
            applyFilter("") // Initial populate
        }
    }

    private fun downloadCore(core: CoreInfo) {
        val ctx = context ?: return
        val progressDialog = ProgressDialog(ctx)
        progressDialog.setTitle("Downloading ${core.displayName}")
        progressDialog.setMessage("Connecting...")
        progressDialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL)
        progressDialog.max = 100
        progressDialog.setCancelable(false)
        progressDialog.show()

        viewLifecycleOwner.lifecycleScope.launch {
            val success = CoreDownloader.downloadCore(ctx, core) { progress, status ->
                // Progress callback runs on IO thread in CoreDownloader, so we need to runOnUi here? 
                // No, suspend functions should be main-safe, but the callback invokes back. 
                // Let's check CoreDownloader implementation... 
                // It calls callback directly. If called from IO context, callback runs in IO.
                // So we should post to main thread or update UI safely.
                // ProgressDialog methods are generally thread-safe or need handler. 
                // Use runOnUiThread just in case, or withContext(Dispatchers.Main) inside callback?
                // Simpler: Just Update UI here if possible. 
                // Actually CoreDownloader runs on IO, so callback comes from IO.
                activity?.runOnUiThread {
                    progressDialog.progress = progress
                    progressDialog.setMessage(status)
                }
            }

            progressDialog.dismiss()
            if (success) {
                Toast.makeText(ctx, "${core.displayName} installed successfully!", Toast.LENGTH_LONG).show()
                loadCores() // Refresh list state
            } else {
                Toast.makeText(ctx, "Failed to install ${core.displayName}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun deleteCore(core: CoreInfo) {
        val ctx = context ?: return
        AlertDialog.Builder(ctx)
            .setTitle("Delete Core")
            .setMessage("Are you sure you want to delete ${core.displayName}?")
            .setPositiveButton("Delete") { _, _ ->
                val success = CoreDownloader.deleteCore(ctx, core)
                if (success) {
                    Toast.makeText(ctx, "${core.displayName} deleted successfully!", Toast.LENGTH_SHORT).show()
                    loadCores()
                } else {
                    Toast.makeText(ctx, "Failed to delete ${core.displayName}", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
    
    override fun onCreateOptionsMenu(menu: android.view.Menu, inflater: android.view.MenuInflater) {
        if (mode == Mode.ADVANCED) {
            menu.add(0, 1001, 0, if (showLegacyCores) "Hide Legacy Cores" else "Show Legacy Cores")
                .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_NEVER)
        }
        super.onCreateOptionsMenu(menu, inflater)
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean {
        if (item.itemId == 1001) {
            showLegacyCores = !showLegacyCores
            item.title = if (showLegacyCores) "Hide Legacy Cores" else "Show Legacy Cores"
            applyFilter(currentSearchQuery)
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    fun setLegacyVisibility(show: Boolean) {
        showLegacyCores = show
        applyFilter(currentSearchQuery)
    }

    fun setFilterStatus(status: FilterStatus) {
        filterStatus = status
        applyFilter(currentSearchQuery)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
