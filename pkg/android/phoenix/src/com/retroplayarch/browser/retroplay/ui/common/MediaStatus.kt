package com.retroplayarch.browser.retroplay.ui.common

/**
 * Robust status for media files in Phoenix.
 * Replaces fragile hardcoded string comparisons.
 */
enum class MediaStatus {
    MISSING,    // File not found in expected folder
    PRESENT,    // File exists in canonical folder
    DOWNLOADING,// Active download in progress
    FAILED,     // Last download/local linking attempt failed
    FALLBACK    // File exists but is not in the official system folder (alias/fuzzy)
}
