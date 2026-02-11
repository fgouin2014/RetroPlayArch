package com.retroplayarch.browser.retroplay.scan

/**
 * Scan status for ROM entries
 * 
 * Part of LPL Decoupling - Phase 43.1
 */
enum class ScanStatus {
    /**
     * ROM discovered but metadata not yet enriched
     */
    DISCOVERED,
    
    /**
     * Metadata successfully enriched from RDB/OpenVGDB
     */
    ENRICHED,
    
    /**
     * Enrichment failed (ROM not found in databases)
     */
    FAILED
}
