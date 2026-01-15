package com.retroplayarch.browser.retroplay

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.retroplayarch.R

class AlphabetManager(
    private val context: Context,
    private val alphabetRow1: LinearLayout,
    private val alphabetRow2: LinearLayout,
    private val alphabetRow3: LinearLayout,
    private val onFilter: (List<GameItem>) -> Unit
) {

    private var allGames: List<GameItem> = emptyList()
    private var currentLetter: String = "#"

    // Colors
    // Colors
    private val primaryColor = getThemeColor(com.google.android.material.R.attr.colorPrimary)
    private val headerColor = getThemeColor(com.google.android.material.R.attr.colorPrimaryContainer)
    private val blackColor = getThemeColor(com.google.android.material.R.attr.colorOnPrimary)

    private fun getThemeColor(attr: Int): Int {
        val typedValue = android.util.TypedValue()
        context.theme.resolveAttribute(attr, typedValue, true)
        return typedValue.data
    }

    fun setup(games: List<GameItem>) {
        this.allGames = games
        setupRows()
        
        // Try to keep current letter if valid for new list
        if (currentLetter != "#" && hasGames(currentLetter)) {
            filterByLetter(currentLetter)
        } else {
            // Find first letter with games and select it
            val firstAvailableLetter = findFirstAvailableLetter()
            currentLetter = firstAvailableLetter
            filterByLetter(currentLetter)
        }
    }
    
    private fun findFirstAvailableLetter(): String {
        val allLetters = listOf("#", "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K",
                                "L", "M", "N", "O", "P", "Q", "R", "S", "T", "U", "V",
                                "W", "X", "Y", "Z")
        
        for (letter in allLetters) {
            if (hasGames(letter)) {
                return letter
            }
        }
        
        return "#" // Fallback if no games at all
    }

    private fun hasGames(letter: String): Boolean {
        return if (letter == "#") {
            allGames.any { it.title.firstOrNull()?.isDigit() == true }
        } else {
            allGames.any { it.title.startsWith(letter, ignoreCase = true) }
        }
    }

    private fun setupRows() {
        val row1 = listOf("#", "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K")
        val row2 = listOf("L", "M", "N", "O", "P", "Q", "R", "S", "T", "U", "V")
        val row3 = listOf("W", "X", "Y", "Z")

        populateRow(alphabetRow1, row1)
        populateRow(alphabetRow2, row2)
        populateRow(alphabetRow3, row3)
    }

    private fun populateRow(row: LinearLayout, letters: List<String>) {
        row.removeAllViews()
        for (letter in letters) {
            val textView = TextView(context).apply {
                text = letter
                textSize = 12f
                setPadding(12, 12, 12, 12)
                gravity = Gravity.CENTER
                minWidth = 50
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f).apply {
                    setMargins(4, 4, 4, 4)
                }
                
                // Style
                setTextColor(primaryColor)
                typeface = android.graphics.Typeface.MONOSPACE
                
                setOnClickListener {
                    filterByLetter(letter)
                }
            }
            row.addView(textView)
        }
    }

    private fun filterByLetter(letter: String) {
        currentLetter = letter
        
        val filtered = if (letter == "#") {
            allGames.filter { it.title.firstOrNull()?.isDigit() == true }
        } else {
            allGames.filter { it.title.startsWith(letter, ignoreCase = true) }
        }

        updateButtonStates()
        onFilter(filtered)
    }

    private fun updateButtonStates() {
        updateRowButtons(alphabetRow1, ::hasGames)
        updateRowButtons(alphabetRow2, ::hasGames)
        updateRowButtons(alphabetRow3, ::hasGames)
    }
    
    private fun updateRowButtons(row: LinearLayout, hasGames: (String) -> Boolean) {
        for (i in 0 until row.childCount) {
            val button = row.getChildAt(i) as TextView
            val letter = button.text.toString()
            val active = hasGames(letter)
            
            // Background Drawable
            val drawable = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 12f
                setStroke(2, primaryColor)
            }

            if (letter == currentLetter) {
                drawable.setColor(primaryColor)
                button.setTextColor(blackColor)
                button.alpha = 1.0f
            } else {
                drawable.setColor(headerColor)
                button.setTextColor(primaryColor)
                button.alpha = if (active) 1.0f else 0.3f
            }
            
            button.background = drawable
            button.isEnabled = active // Disable click if no games
        }
    }
    
    fun updateGames(newGames: List<GameItem>) {
        this.allGames = newGames
        updateButtonStates()
        filterByLetter(currentLetter)
    }
}
