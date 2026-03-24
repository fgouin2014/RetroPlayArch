package com.retroplayarch.browser.retroplay.scan

/**
 * Scan status for ROM entries
 * 
 * Part of LPL Decoupling - Phase 43.1
 */
/**
 * Status for local identification (RDB, OpenVGDB, Gamelist)
 */
enum class LocalStatus {
    /**
     * ROM discovered but metadata not yet checked locally
     */
    DISCOVERED,
    
    /**
     * Metadata successfully found in local databases
     */
    IDENTIFIED,
    
    /**
     * Not found in any local database
     */
    FAILED,

    /**
     * File marked as missing from the physical storage (PHOENIX V9)
     */
    MISSING
}

/**
 * Status for online metadata scraping (ScreenScraper.fr)
 */
enum class RemoteStatus {
    /**
     * Online scraping not yet attempted
     */
    NONE,
    
    /**
     * Metadata successfully scraped from ScreenScraper
     */
    SCRAPED,
    
    /**
     * Game was found but information was missing/incomplete
     */
    MISSING,
    
    /**
     * Scraping failed (Network error, API limit)
     */
    FAILED
}
