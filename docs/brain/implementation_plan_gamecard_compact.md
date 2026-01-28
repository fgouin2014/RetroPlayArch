# Implementation Plan - Compact GameCard Text Area

## Goal Description
Reduce the vertical size of the text area in `GameCard` to make the card more compact, as requested by the user ("reduire la zone ou le texte se trouve").

## Proposed Changes

### [UI] GameCard Compact Footer
**File:** [GameCard.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/GameCard.kt)

- **Reduce Height**: Change fixed height from `44.dp` to `36.dp`.
- **Reduce Padding**: Change vertical padding from `4.dp` to `2.dp`.
- **Typography Check**: Ensure `bodySmall` fits comfortably. 
    - If 2 lines are tight, we might switch to `labelSmall` or stick to 2 lines with tighter leading.

#### [MODIFY] [GameCard.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/GameCard.kt)

```kotlin
// BEFORE
Box(
    modifier = Modifier
        .fillMaxWidth()
        .height(44.dp)
        .padding(horizontal = 8.dp, vertical = 4.dp)
)

// AFTER
Box(
    modifier = Modifier
        .fillMaxWidth()
        .height(36.dp) // Reduced height
        .padding(horizontal = 8.dp, vertical = 2.dp) // Reduced padding
)
```

## Verification Plan

### Manual Verification
- **Visual Check**: Verify that the text (Game Title or Runtime) is still readable.
- **Truncation**: Check how 2-line titles behave (ellipsis should work).
- **Layout**: Ensure the card looks balanced and the text doesn't touch the edges uncomfortably.
