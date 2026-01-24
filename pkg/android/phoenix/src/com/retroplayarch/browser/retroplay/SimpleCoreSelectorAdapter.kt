package com.retroplayarch.browser.retroplay

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.retroplayarch.R

/**
 * Standardized adapter for core selection lists in Phoenix.
 * Supports filtering and visual selection highlighting.
 */
class SimpleCoreSelectorAdapter(
    private val allCores: List<CoreInfo>,
    private val onItemSelected: (CoreInfo) -> Unit
) : RecyclerView.Adapter<SimpleCoreSelectorAdapter.ViewHolder>() {

    private var filteredCores = allCores
    private var selectedIndex = -1

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.text_core_name)
        val id: TextView = view.findViewById(R.id.text_core_id)
        val root: View = view
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_core_simple, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val core = filteredCores[position]
        holder.name.text = core.displayName
        holder.id.text = core.id

        // Selection Highlighting
        val isSelected = position == selectedIndex
        holder.root.isSelected = isSelected
        
        // Material You / Phoenix Highlight logic
        if (isSelected) {
            holder.root.setBackgroundResource(R.drawable.selected_item_background)
            // Use standard logic for "selected" text contrast
            val onPrimary = com.google.android.material.color.MaterialColors.getColor(holder.root, com.google.android.material.R.attr.colorOnPrimary)
            holder.name.setTextColor(onPrimary)
            holder.id.setTextColor(onPrimary)
        } else {
            holder.root.setBackgroundResource(android.R.color.transparent)
            val primary = com.google.android.material.color.MaterialColors.getColor(holder.root, com.google.android.material.R.attr.colorPrimary)
            val secondaryText = com.google.android.material.color.MaterialColors.getColor(holder.root, com.google.android.material.R.attr.colorOnSurfaceVariant)
            holder.name.setTextColor(primary)
            holder.id.setTextColor(secondaryText)
        }

        holder.root.setOnClickListener {
            val oldIndex = selectedIndex
            selectedIndex = holder.bindingAdapterPosition
            notifyItemChanged(oldIndex)
            notifyItemChanged(selectedIndex)
            onItemSelected(core)
        }
    }

    override fun getItemCount() = filteredCores.size

    fun getSelectedCore(): CoreInfo? {
        return if (selectedIndex in filteredCores.indices) filteredCores[selectedIndex] else null
    }

    fun filter(query: String) {
        val oldSelectedCore = getSelectedCore()
        
        filteredCores = if (query.isEmpty()) {
            allCores
        } else {
            allCores.filter { it.displayName.contains(query, ignoreCase = true) || it.id.contains(query, ignoreCase = true) }
        }
        
        // Restore selection if item still in list
        selectedIndex = filteredCores.indexOf(oldSelectedCore)
        
        notifyDataSetChanged()
    }
}
