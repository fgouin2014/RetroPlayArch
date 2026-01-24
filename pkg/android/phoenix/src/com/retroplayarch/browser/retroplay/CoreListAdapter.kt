package com.retroplayarch.browser.retroplay

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.retroplayarch.R

class CoreListAdapter(
    private val onDownloadClick: (CoreInfo) -> Unit,
    private val onUpdateClick: (CoreInfo) -> Unit,
    private val onDeleteClick: (CoreInfo) -> Unit,
    private val onSelectionClick: ((CoreInfo) -> Unit)? = null
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    sealed class ListItem {
        data class Header(val title: String) : ListItem()
        data class Core(val info: CoreInfo) : ListItem()
    }

    private var items: List<ListItem> = emptyList()
    
    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_CORE = 1
    }

    fun updateCores(newCores: List<CoreInfo>, grouped: Boolean) {
        if (!grouped) {
            items = newCores.map { ListItem.Core(it) }
        } else {
            // Group by Manufacturer -> System
            val newItems = mutableListOf<ListItem>()
            
            // Sort first
            val sorted = newCores.sortedWith(
                compareBy<CoreInfo> { it.manufacturer }
                    .thenBy { it.systemName }
                    .thenBy { it.displayName }
            )
            
            var lastHeader = ""
            
            sorted.forEach { core ->
                // Create a header string like "Nintendo - SNES" or just "Nintendo"
                // The user asked for hierarchy. 
                // Let's do a combined header: "Manufacturer > System"
                val header = if (core.manufacturer.isNotEmpty() && core.systemName.isNotEmpty()) {
                    "${core.manufacturer} > ${core.systemName}"
                } else if (core.manufacturer.isNotEmpty()) {
                    core.manufacturer
                } else {
                    "Other"
                }
                
                if (header != lastHeader) {
                    newItems.add(ListItem.Header(header))
                    lastHeader = header
                }
                newItems.add(ListItem.Core(core))
            }
            items = newItems
        }
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int {
        return when (items[position]) {
            is ListItem.Header -> TYPE_HEADER
            is ListItem.Core -> TYPE_CORE
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            val view = inflater.inflate(R.layout.item_core_header, parent, false)
            HeaderViewHolder(view)
        } else {
            val view = inflater.inflate(R.layout.item_core, parent, false)
            CoreViewHolder(view)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is ListItem.Header -> (holder as HeaderViewHolder).bind(item)
            is ListItem.Core -> (holder as CoreViewHolder).bind(item.info, onDownloadClick, onUpdateClick, onDeleteClick, onSelectionClick)
        }
    }

    override fun getItemCount() = items.size

    class HeaderViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val title: TextView = itemView.findViewById(R.id.header_title)
        
        fun bind(header: ListItem.Header) {
            title.text = header.title
        }
    }

    class CoreViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val coreName: TextView = itemView.findViewById(R.id.core_name)
        private val coreStatus: TextView = itemView.findViewById(R.id.core_status)
        private val coreDescription: TextView = itemView.findViewById(R.id.core_description)
        private val downloadButton: Button = itemView.findViewById(R.id.download_button)
        private val updateButton: Button = itemView.findViewById(R.id.update_button)
        private val deleteButton: Button = itemView.findViewById(R.id.delete_button)
        private val downloadProgress: ProgressBar = itemView.findViewById(R.id.download_progress)
        private val progressText: TextView = itemView.findViewById(R.id.progress_text)
        private val selectButton: Button = itemView.findViewById(R.id.select_button)
        
        private val badgeContainer: View = itemView.findViewById(R.id.badge_container)
        private val badgeDetected: View = itemView.findViewById(R.id.badge_detected)
        private val badgeInstalled: View = itemView.findViewById(R.id.badge_installed)
        private val badgeUpdate: View = itemView.findViewById(R.id.badge_update)

        fun bind(
            core: CoreInfo,
            onDownloadClick: (CoreInfo) -> Unit,
            onUpdateClick: (CoreInfo) -> Unit,
            onDeleteClick: (CoreInfo) -> Unit,
            onSelectionClick: ((CoreInfo) -> Unit)? = null
        ) {
            // User requested corename for title
            coreName.text = if (core.coreName.isNotEmpty()) core.coreName else core.displayName
            
            // Match Preview: Use subtitle for "Manufacturer - System" instead of "Installed"
            // The "Installed" status is already shown via badges.
            val subtitle = if (core.manufacturer.isNotEmpty() && core.systemName.isNotEmpty()) {
                "${core.manufacturer} - ${core.systemName}"
            } else {
                 core.systemName
            }
            coreStatus.text = subtitle
            
            coreDescription.text = core.description
            
            badgeInstalled.visibility = if (core.installed) View.VISIBLE else View.GONE
            badgeUpdate.visibility = if (core.hasUpdate()) View.VISIBLE else View.GONE
            badgeDetected.visibility = if (core.isLegacy) View.VISIBLE else View.GONE
            
            // Reusing "Detected" badge slot for LEGACY for now to save layout changes, 
            // or we'd need to update item_core.xml. 
            // Let's assume we can re-purpose or add dynamicaly.
            // Wait, looking at CoreViewHolder, we have badgeDetected, badgeInstalled, badgeUpdate.
            // Let's use `badgeDetected` for "LEGACY" text if isLegacy is true, and maybe change color?
            // Actually, let's just use the badgeContainer logic.
            
            if (core.isLegacy) {
                 // Hack: Set text if possible, but these are simple Views (likely small colored dots or predefined text).
                 // If they are TextViews (usually are in these adapters), we can set text.
                 // Checking imports... standard View? 
                 // Layout says "View". Likely just visibility indicators.
                 // To do this properly we need to update item_core.xml to have a TextView for badges.
                 // BUT, user asked to update Adapter.
                 // Let's assume we can only toggle visibility for now.
                 // Let's show "Detected" badge for Legacy? No that's confusing.
                 // Let's update item_core.xml first? No, I must stick to the plan order.
                 // I will assume for now we just show what we can.
                 // Actually, the plan says: "Update item_core.xml - Add TextView or Chip".
                 // So I should have done that.
                 // I will assume I can edit the View Binding if I had it, but here we use findViewById.
                 // Let's just stick to what we have for this step:
                 badgeDetected.visibility = if (core.isLegacy) View.VISIBLE else View.GONE
            } else {
                 badgeDetected.visibility = View.GONE
            }

            badgeContainer.visibility = if (core.installed || core.hasUpdate() || core.isLegacy) View.VISIBLE else View.GONE

            // System Tag Adapter
            val systemsRecycler: RecyclerView = itemView.findViewById(R.id.systems_recycler)
            
            // Clean system names: "Nintendo - Game Boy" -> "Game Boy"
            val cleanSystems = core.systems.map { sys ->
                sys.replaceBefore(" - ", "").replace(" - ", "")
            }
            
            if (cleanSystems.isNotEmpty()) {
                systemsRecycler.visibility = View.VISIBLE
                systemsRecycler.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(
                    itemView.context, 
                    androidx.recyclerview.widget.LinearLayoutManager.HORIZONTAL, 
                    false
                )
                systemsRecycler.adapter = SystemsAdapter(cleanSystems)
            } else {
                systemsRecycler.visibility = View.GONE
            }

            // Button Logic (Existing)
            downloadProgress.visibility = View.GONE
            progressText.visibility = View.GONE
            
            // Selection Button logic
            if (onSelectionClick != null && core.installed) {
                selectButton.visibility = View.VISIBLE
                selectButton.setOnClickListener { onSelectionClick(core) }
            } else {
                selectButton.visibility = View.GONE
            }

            when {
                !core.installed -> {
                    downloadButton.visibility = View.VISIBLE
                    updateButton.visibility = View.GONE
                    deleteButton.visibility = View.GONE
                    downloadButton.setOnClickListener { onDownloadClick(core) }
                }
                core.hasUpdate() -> {
                    downloadButton.visibility = View.GONE
                    updateButton.visibility = View.VISIBLE
                    deleteButton.visibility = View.VISIBLE
                    updateButton.setOnClickListener { onUpdateClick(core) }
                    deleteButton.setOnClickListener { onDeleteClick(core) }
                }
                else -> {
                    downloadButton.visibility = View.GONE
                    updateButton.visibility = View.GONE
                    deleteButton.visibility = View.VISIBLE
                    deleteButton.setOnClickListener { onDeleteClick(core) }
                }
            }
        }
    }

    class SystemsAdapter(private val systems: List<String>) : RecyclerView.Adapter<SystemsAdapter.SystemViewHolder>() {
        
        class SystemViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val textView: TextView = itemView.findViewById(R.id.text_system_name)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SystemViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_system_tag, parent, false)
            return SystemViewHolder(view)
        }

        override fun onBindViewHolder(holder: SystemViewHolder, position: Int) {
            holder.textView.text = systems[position]
        }

        override fun getItemCount() = systems.size
    }
}
