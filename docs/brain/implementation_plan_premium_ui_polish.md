# Implementation Plan: Premium UI Polish & Material You Integration

Enhance the visual appeal and consistency of RetroPlayArch by unifying game cards and deepening dynamic theming.

## Proposed Changes

### [Component] UI Components - Premium Game Card

#### [DELETE] LibraryGameCard (in LibraryScreen.kt)
- Remove local implementation to avoid duplication.

#### [MODIFY] [PremiumGameCard.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/PremiumGameCard.kt)
- Refine the unified card component based on feedback:
  - **Layout**: Move title and metadata *below* the artwork area (removing the overlay) to avoid obscuring the boxart.
  - **Typography**: 
    - Remove forced `uppercase()` on System and Genre labels.
    - Reduce font weights from `Black` to `Bold/SemiBold` for better readability.
    - Use theme-aware colors (`onSurface`) instead of forced white.
  - **System Badge**: Make the system label more subtle and integrated.
  - **Maintained Features**: 3:4 Artwork aspect ratio, Material You glow shadows, and spring micro-animations.

### [Component] Screens - Library & Dashboard

#### [MODIFY] [LibraryScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryScreen.kt)
- Use the new `PremiumGameCard` in the `LazyVerticalGrid`.
- Adjust grid cells to accommodate the new card dimensions.

#### [MODIFY] [DashboardScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardScreen.kt) / [DashboardSections](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/DashboardSections.kt)
- Update "Continue Playing" and "Favorites" sections to use `PremiumGameCard`.

### [Component] Global Polish

#### [MODIFY] [ThemeManager.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/util/ThemeManager.kt)
- Optimize palette extraction to handle edge cases (e.g., pure white or pure black backgrounds in logos).
- Add a "Subtle Surface" utility that generates a color between background and primary for cards.

## Verification Plan

### Manual Verification
1.  **Visual Audit**: Navigate to the Library and Dashboard to verify that all game cards are consistent and look "premium".
2.  **Material You Check**: Confirm that cards for different games (e.g., Mario vs. Batman) have distinct shadow glows matching their boxart.
3.  **Performance Check**: Ensure smooth scrolling in the Library with the new cards (verify `ThemeManager` cache is working).
4.  **Interaction Check**: Verify that clicking cards still navigates correctly to the Game Details screen.
