# Implementation Plan - Restore Core Selector in Details

The user has explicitly requested to keep the **direct access to the Core Selector**, but positioned **ABOVE** the Play button to allow for **more display space** (Dropdown style with full name).

## Goal Description
Restore the "Sélecteur de Cœurs" as a full-width Dropdown positioned immediately above the "Play" button in the bottom pinned area.

## User Review Required
> [!NOTE]
> The bottom bar will now contain two stacked full-width controls:
> 1. Core Selector Dropdown (Top)
> 2. PLAY Button (Bottom)

## Proposed Changes

### [GameDetailsScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsScreen.kt)

- **Modify Bottom Bar**:
    - Change the container from `Row` to `Column`.
    - **Element 1 (Top)**: Core Selector `OutlinedButton`.
        - Modifier: `fillMaxWidth()`
        - Content: Label "Cœur", Selected Core Name, Dropdown Arrow.
    - **Element 2 (Bottom)**: Play `Button`.
        - Modifier: `fillMaxWidth()`
        - Content: "PLAY" icon and text.

#### [MODIFY] [GameDetailsScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsScreen.kt)

```kotlin
// In the Bottom Bar Surface
Column(
    modifier = Modifier
        .padding(16.dp)
        .navigationBarsPadding(),
    verticalArrangement = Arrangement.spacedBy(8.dp) // Gap between buttons
) {
    // [NEW] Core Selector Dropdown Trigger (Full Width)
    OutlinedButton(
        onClick = { showCoreDialog = true },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Cœur", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(
                    text = uiState.selectedCoreName.ifEmpty { "Défaut" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }

    // Existing Play Button (Full Width)
    Button(
        onClick = { ... },
        modifier = Modifier.fillMaxWidth().height(56.dp),
        ...
    ) { ... }
}
```

## Verification Plan

### Manual Verification
1.  **Visual Check**: Verify the bottom bar is taller and contains two stacked buttons.
2.  **Readability**: Check that the Core Name has ample space to display long names.
3.  **Interaction**: Verify both buttons work as expected.
