package com.retroplayarch.browser.filemanager

import android.graphics.Color
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.imageview.ShapeableImageView
import com.retroplayarch.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FileAdapter(
    private var items: MutableList<FileItem>,
    private val onItemClick: (FileItem, Int) -> Unit,
    private val onItemLongClick: (FileItem, Int) -> Unit
) : RecyclerView.Adapter<FileAdapter.ViewHolder>() {

    var isSelectionMode = false
    private val selectedIndices = mutableSetOf<Int>()

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ShapeableImageView = view.findViewById(R.id.file_icon)
        val name: TextView = view.findViewById(R.id.file_name)
        val details: TextView = view.findViewById(R.id.file_details)
        val container: View = view.findViewById(R.id.file_container)
        val checkbox: CheckBox = view.findViewById(R.id.file_checkbox)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_file_row, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]

        // Data Binding
        holder.name.text = item.name
        
        val dateStr = if (item.date > 0) SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(item.date)) else ""
        val sizeStr = if (item.isDirectory) "DIR" else formatSize(item.size)
        holder.details.text = "$dateStr | $sizeStr"

        // Icon Logic
        if (item.isDirectory) {
            holder.icon.setImageResource(R.drawable.ic_folder_open_24)
            holder.icon.setColorFilter(Color.parseColor("#FFD600")) // Yellow
            holder.icon.setBackgroundColor(Color.TRANSPARENT)
        } else {
            holder.icon.setImageResource(R.drawable.ic_save_24) // Generic File
            // Check extension for specific logic?
            holder.icon.setColorFilter(Color.parseColor("#00E5FF")) // Cyan
            holder.icon.setBackgroundColor(Color.TRANSPARENT)
        }

        // Selection Logic
        val isSelected = selectedIndices.contains(position)
        holder.container.setBackgroundColor(if (isSelected) Color.parseColor("#3300E5FF") else Color.TRANSPARENT)
        
        if (isSelectionMode) {
            holder.checkbox.visibility = View.VISIBLE
            holder.checkbox.isChecked = isSelected
        } else {
            holder.checkbox.visibility = View.GONE
        }

        // Listeners
        holder.container.setOnClickListener {
            if (isSelectionMode) {
                toggleSelection(position)
            } else {
                onItemClick(item, position)
            }
        }

        holder.container.setOnLongClickListener {
            onItemLongClick(item, position)
            true
        }
    }

    private fun formatSize(size: Long): String {
        if (size < 1024) return "$size B"
        val kb = size / 1024
        if (kb < 1024) return "$kb KB"
        val mb = kb / 1024
        return "$mb MB"
    }

    fun toggleSelection(position: Int) {
        if (selectedIndices.contains(position)) {
            selectedIndices.remove(position)
        } else {
            selectedIndices.add(position)
        }
        notifyItemChanged(position)
        
        // Auto-exit selection properties checked by activity
    }
    
    fun enterSelectionMode(initialPosition: Int) {
        isSelectionMode = true
        selectedIndices.clear()
        selectedIndices.add(initialPosition)
        notifyDataSetChanged()
    }

    fun exitSelectionMode() {
        isSelectionMode = false
        selectedIndices.clear()
        notifyDataSetChanged()
    }
    
    fun getSelectedFiles(): List<FileItem> {
        return selectedIndices.map { items[it] }
    }

    override fun getItemCount() = items.size

    fun updateData(newItems: List<FileItem>) {
        items.clear()
        items.addAll(newItems)
        // exitSelectionMode() // Don't auto exit on update to allow refresh?
        // Actually, if directory changes, we MUST exit selection mode
        exitSelectionMode()
        notifyDataSetChanged()
    }
}
