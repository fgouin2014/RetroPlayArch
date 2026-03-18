package com.retroplayarch.browser.retroplay.util

/**
 * RomanNumeralUtils - Utilities for converting between Roman and Arabic numerals, 
 * ampersands, and de-accenting game titles.
 */
object RomanNumeralUtils {

    private val romanToArabicMap = mapOf(
        "I" to "1",
        "II" to "2",
        "III" to "3",
        "IV" to "4",
        "V" to "5",
        "VI" to "6",
        "VII" to "7",
        "VIII" to "8",
        "IX" to "9",
        "X" to "10"
    )

    private val arabicToRomanMap = romanToArabicMap.entries.associate { it.value to it.key }

    /**
     * Replaces Roman numerals with Arabic numerals at the end of a string or as standalone words.
     * e.g. "Street Fighter II" -> "Street Fighter 2"
     */
    fun replaceRomanWithArabic(input: String): String {
        var result = input
        val sortedRomans = romanToArabicMap.keys.sortedByDescending { it.length }
        
        for (roman in sortedRomans) {
            val arabic = romanToArabicMap[roman]!!
            // PHOENIX: Added IGNORE_CASE to match lowercase 'iii'
            val regex = Regex("(?<=\\s|^)$roman(?=\\s|\$|[:!?.'])", RegexOption.IGNORE_CASE)
            if (result.contains(roman, ignoreCase = true)) {
                result = result.replace(regex, arabic)
            }
        }
        return result
    }

    /**
     * Replaces Arabic numerals with Roman numerals at the end of a string or as standalone words.
     * e.g. "Street Fighter 2" -> "Street Fighter II"
     */
    fun replaceArabicWithRoman(input: String): String {
        var result = input
        for (arabic in arabicToRomanMap.keys) {
            val roman = arabicToRomanMap[arabic]!!
            val regex = Regex("(?<=\\s|^)$arabic(?=\\s|\$|[:!?.'])")
            if (result.contains(arabic)) {
                result = result.replace(regex, roman)
            }
        }
        return result
    }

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
