package com.retroplayarch.browser.retroplay.util

/**
 * RomanNumeralUtils - Utilities for converting between Roman and Arabic numerals, 
 * ampersands, and de-accenting game titles.
 */
object RomanNumeralUtils {

    /**
     * Swaps & with "and" or vice versa.
     */
    fun swapAmpersand(input: String): String {
        return if (input.contains("&")) {
            input.replace("&", "and")
        } else if (input.contains(" and ", ignoreCase = true)) {
            val regex = Regex(" and ", RegexOption.IGNORE_CASE)
            input.replace(regex, " & ")
        } else {
            input
        }
    }

    /**
     * Normalizes accented characters (e.g., Pokémon -> Pokemon).
     */
    fun deAccent(input: String): String {
        val nfdNormalizedString = java.text.Normalizer.normalize(input, java.text.Normalizer.Form.NFD)
        val pattern = java.util.regex.Pattern.compile("\\p{InCombiningDiacriticalMarks}+")
        return pattern.matcher(nfdNormalizedString).replaceAll("")
    }
}
