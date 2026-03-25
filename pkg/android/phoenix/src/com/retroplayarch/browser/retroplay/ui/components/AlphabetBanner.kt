package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * PHOENIX UI: A grid-based alphabet selector used for quick library navigation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlphabetBanner(
    availableLetters: Set<String>,
    currentLetter: String,
    onLetterSelected: (String) -> Unit
) {
    val allLetters = listOf("#") + ('A'..'Z').map { it.toString() }
    
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        maxItemsInEachRow = 13
    ) {
        allLetters.forEach { letter ->
            val isAvailable = availableLetters.contains(letter)
            val isSelected = currentLetter == letter || (letter == "#" && currentLetter == "#")
            
            Surface(
                onClick = { if (isAvailable) onLetterSelected(if (isSelected) "" else letter) },
                enabled = isAvailable,
                shape = RoundedCornerShape(6.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primary 
                        else if (isAvailable) MaterialTheme.colorScheme.surface
                        else Color.Transparent,
                border = if (isAvailable && !isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = letter,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else if (isAvailable) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
                    )
                }
            }
        }
    }
}
