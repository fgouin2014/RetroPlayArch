package com.retroplayarch.browser.retroplay

/**
 * Maps console systems to their compatible LibRetro cores
 */
object CoreMapping {
    
    /**
     * Mapping of playlist names to compatible core IDs
     */
    private val consoleToCoreMappings = mapOf(
        // Nintendo
        "Nintendo - Game Boy" to listOf("gambatte", "mgba", "sameboy", "tgbdual"),
        "Nintendo - Game Boy Advance" to listOf("mgba", "vba_next", "gpsp"),
        "Nintendo - Game Boy Color" to listOf("gambatte", "mgba", "sameboy", "tgbdual"),
        "Nintendo - Nintendo Entertainment System" to listOf("fceumm", "nestopia", "quicknes", "mesen"),
        "Nintendo - Super Nintendo Entertainment System" to listOf("snes9x", "bsnes_mercury_balanced", "snes9x2010"),
        "Nintendo - Nintendo 64" to listOf("mupen64plus_next", "parallel_n64"),
        "Nintendo - Nintendo DS" to listOf("melonds", "desmume"),
        
        // Sega
        "Sega - Master System - Mark III" to listOf("genesis_plus_gx", "picodrive"),
        "Sega - Mega Drive - Genesis" to listOf("genesis_plus_gx", "picodrive", "blastem"),
        "Sega - Game Gear" to listOf("genesis_plus_gx", "picodrive"),
        "Sega - Saturn" to listOf("yabause", "kronos"),
        "Sega - Dreamcast" to listOf("flycast", "redream"),
        
        // Sony
        "Sony - PlayStation" to listOf("pcsx_rearmed", "swanstation", "beetle_psx", "beetle_psx_hw"),
        "Sony - PlayStation Portable" to listOf("ppsspp"),
        
        // Atari
        "Atari - 2600" to listOf("stella"),
        "Atari - 7800" to listOf("prosystem"),
        "Atari - Lynx" to listOf("handy", "beetle_lynx"),
        
        // Bandai
        "Bandai - WonderSwan" to listOf("mednafen_wswan", "beetle_wswan"),
        "Bandai - WonderSwan Color" to listOf("mednafen_wswan", "beetle_wswan"),
        
        // NEC
        "NEC - PC Engine - TurboGrafx 16" to listOf("mednafen_pce_fast", "beetle_pce_fast"),
        "NEC - PC Engine CD - TurboGrafx-CD" to listOf("mednafen_pce_fast", "beetle_pce_fast"),
        
        // SNK
        "SNK - Neo Geo Pocket" to listOf("mednafen_ngp", "race"),
        "SNK - Neo Geo Pocket Color" to listOf("mednafen_ngp", "race"),
        
        // Arcade
        "MAME" to listOf("mame", "mamearcade", "mame2003", "mame2003_plus", "mame2010", "fbneo"),
        "FBNeo - Arcade Games" to listOf("fbneo", "fbalpha2012"),
        "Capcom - CP System I" to listOf("fbalpha2012_cps1", "fbneo"),
        "Capcom - CP System II" to listOf("fbalpha2012_cps2", "fbneo"),
        "Capcom - CP System III" to listOf("fbalpha2012_cps3", "fbneo"),
        "SNK - Neo Geo" to listOf("fbalpha2012_neogeo", "fbneo"),

        // Irem
        "Irem" to listOf("mame", "fbneo"),
        "Irem - M72" to listOf("mame", "fbneo"),
        "Irem - M92" to listOf("mame", "fbneo"),
        "Irem - M107" to listOf("mame", "fbneo"),
        "Irem - Classics" to listOf("mame", "fbneo"),
        
        // Microsoft
        "Microsoft - MSX - MSX2 - MSX2P - MSX Turbo R" to listOf("fmsx", "bluemsx"),
        "Microsoft - MS-DOS" to listOf("dosbox_pure", "dosbox_svn"),
        
        // Arcade Manufacturers (Playlists named after manufacturer)
        "Data East" to listOf("fbneo", "mame"),
        "Konami" to listOf("fbneo", "mame"),
        "Taito" to listOf("fbneo", "mame"),
        "Namco" to listOf("fbneo", "mame"),
        "Midway" to listOf("fbneo", "mame"),
        "Technos" to listOf("fbneo", "mame"),
        "Irem" to listOf("fbneo", "mame"),
        "Irem - M72" to listOf("fbneo", "mame"),
        "Irem - M92" to listOf("fbneo", "mame"),
        "Irem - M107" to listOf("fbneo", "mame"),
        "Irem - Classics" to listOf("fbneo", "mame"),
        "Capcom" to listOf("fbneo", "mame"),
        "SNK" to listOf("fbneo", "mame"),
        "DataEast" to listOf("fbneo", "mame"),
        "Cinematronics" to listOf("fbneo", "mame"),
        "Incredible Technologies" to listOf("fbneo", "mame"),
        "Leland" to listOf("fbneo", "mame"),
        "Eolith" to listOf("fbneo", "mame"),
        "Sammy" to listOf("fbneo", "mame"),
        "Kaneko" to listOf("fbneo", "mame"),
        "Banpresto" to listOf("fbneo", "mame"),
        "Psikyo" to listOf("fbneo", "mame"),
        "Cave" to listOf("fbneo", "mame"),
        "Visco" to listOf("fbneo", "mame"),
        "Seta" to listOf("fbneo", "mame")
    )
    
    /**
     * Display names for cores
     */
    private val coreDisplayNames = mapOf(
        // Nintendo
        "gambatte" to "Gambatte",
        "mgba" to "mGBA",
        "sameboy" to "SameBoy",
        "tgbdual" to "TGB Dual",
        "vba_next" to "VBA Next",
        "gpsp" to "gpSP",
        "fceumm" to "FCEUmm",
        "nestopia" to "Nestopia UE",
        "quicknes" to "QuickNES",
        "mesen" to "Mesen",
        "snes9x" to "Snes9x",
        "bsnes_mercury_balanced" to "bsnes-mercury Balanced",
        "snes9x2010" to "Snes9x 2010",
        "mupen64plus_next" to "Mupen64Plus-Next",
        "parallel_n64" to "ParaLLEl N64",
        "melonds" to "melonDS",
        "desmume" to "DeSmuME",
        
        // Sega
        "genesis_plus_gx" to "Genesis Plus GX",
        "picodrive" to "PicoDrive",
        "blastem" to "BlastEm",
        "yabause" to "Yabause",
        "kronos" to "Kronos",
        "flycast" to "Flycast",
        "redream" to "Redream",
        
        // Sony
        "pcsx_rearmed" to "PCSX ReARMed",
        "swanstation" to "SwanStation",
        "beetle_psx" to "Beetle PSX",
        "beetle_psx_hw" to "Beetle PSX HW",
        "ppsspp" to "PPSSPP",
        
        // Atari
        "stella" to "Stella",
        "prosystem" to "ProSystem",
        "handy" to "Handy",
        "beetle_lynx" to "Beetle Lynx",
        
        // Bandai
        "mednafen_wswan" to "Mednafen WonderSwan",
        "beetle_wswan" to "Beetle WonderSwan",
        
        "mednafen_pce_fast" to "Mednafen PCE Fast",
        "beetle_pce_fast" to "Beetle PCE Fast",
        
        // SNEX
        "mednafen_supafaust" to "Supafaust (Unstable)",

        // SNK
        "mednafen_ngp" to "Mednafen NGP",
        "race" to "RACE",
        
        // Arcade
        "mame" to "MAME (Current)",
        "mamearcade" to "MAME Arcade (Current)",
        "mame2003" to "MAME 2003 (0.78)",
        "mame2003_plus" to "MAME 2003-Plus",
        "mame2010" to "MAME 2010 (0.139)",
        "fbneo" to "FBNeo",
        "fbalpha2012" to "FB Alpha 2012",
        "fbalpha2012_cps1" to "FB Alpha 2012 CPS-1",
        "fbalpha2012_cps2" to "FB Alpha 2012 CPS-2",
        "fbalpha2012_cps3" to "FB Alpha 2012 CPS-3",
        "fbalpha2012_neogeo" to "FB Alpha 2012 Neo Geo",
        
        // Microsoft
        "fmsx" to "fMSX",
        "bluemsx" to "blueMSX",
        "dosbox_pure" to "DOSBox Pure",
        "dosbox_svn" to "DOSBox-SVN"
    )
    
    /**
     * Recommended core for each console (first choice)
     */
    private val recommendedCores = mapOf(
        "Nintendo - Game Boy" to "gambatte",
        "Nintendo - Game Boy Advance" to "mgba",
        "Nintendo - Game Boy Color" to "gambatte",
        "Nintendo - Nintendo Entertainment System" to "fceumm",
        "Nintendo - Famicom" to "fceumm",
        "Nintendo - Super Nintendo Entertainment System" to "snes9x",
        "Nintendo - Nintendo 64" to "mupen64plus_next",
        "Sega - Master System - Mark III" to "genesis_plus_gx",
        "Sega - Master System" to "genesis_plus_gx",
        "Sega - Mega Drive - Genesis" to "genesis_plus_gx",
        "Sega - Game Gear" to "genesis_plus_gx",
        "Sony - PlayStation" to "pcsx_rearmed",
        "Atari - 2600" to "stella",
        "Atari - 7800" to "prosystem",
        "Atari - Lynx" to "handy",
        "MAME" to "mame",
        "FBNeo - Arcade Games" to "fbneo",
        "Capcom - CP System I" to "fbalpha2012_cps1",
        "Capcom - CP System II" to "fbalpha2012_cps2",
        "Capcom - CP System III" to "fbalpha2012_cps3",
        "SNK - Neo Geo" to "fbalpha2012_neogeo",
        "Irem" to "fbneo",
        "Irem - M72" to "mame",
        "Irem - M92" to "mame",
        "Irem - M107" to "mame",
        "Irem - Classics" to "mame",
        "Data East" to "fbneo",
        "Konami" to "fbneo",
        "Capcom" to "fbneo",
        "SNK" to "fbneo",
        "DataEast" to "fbneo"
    )
    
    /**
     * Get compatible cores for a console
     */
    fun getCoresForConsole(consoleName: String): List<String> {
        // 1. Exact Match
        val exactMatch = consoleToCoreMappings[consoleName]
        if (exactMatch != null) return exactMatch

        // 2. Normalized Match
        val normalizedInput = normalizeSystemName(consoleName)
        val normalizedMatch = consoleToCoreMappings.entries.find { 
            normalizeSystemName(it.key) == normalizedInput 
        }?.value
        if (normalizedMatch != null) return normalizedMatch

        val fuzzyResult = consoleToCoreMappings.entries.find { 
            val normalizedKey = normalizeSystemName(it.key)
            normalizedKey.contains(normalizedInput) || normalizedInput.contains(normalizedKey)
        }?.value
        if (fuzzyResult != null) return fuzzyResult

        // 4. Arcade Fallback (Crucial for unknown manufacturers)
        val arcadeKeywords = listOf("arcade", "mame", "fbneo", "fba", "cps", "neogeo", "dataeast", "konami", "taito", "namco", "midway", "irot", "iremu", "irem", "snk", "capcom", "leland", "eolith", "cinematronics")
        if (arcadeKeywords.any { normalizedInput.contains(it) }) {
            return listOf("fbneo", "mame")
        }

        return emptyList()
    }

    /**
     * Normalize system name for comparison (Standardizing LibRetro formats)
     */
    private fun normalizeSystemName(name: String): String {
        return name.lowercase()
            .replace("nintendo - ", "")
            .replace("sega - ", "")
            .replace("sony - ", "")
            .replace("atari - ", "")
            .replace("snk - ", "")
            .replace("nec - ", "")
            .replace("bandai - ", "")
            .replace("microsoft - ", "")
            .replace("3dobatch", "3do")
            .replace("super nintendo entertainment system", "super nintendo")
            .replace("nintendo entertainment system", "nes") // Kept as fall-through internal norm
            .replace("mark iii", "master system")
            .replace("genesis", "mega drive")
            .replace(" - ", " ")
            .replace("-", " ")
            .trim()
    }
    
    /**
     * Get display name for a core
     */
    fun getCoreDisplayName(coreId: String): String {
        return coreDisplayNames[coreId] ?: coreId.capitalize()
    }
    
    /**
     * Get recommended core for a console
     */
    fun getRecommendedCore(consoleName: String): String? {
        // 1. Exact Match
        val exact = recommendedCores[consoleName]
        if (exact != null) return exact
        
        // 2. Normalized Match 
        val normalizedInput = normalizeSystemName(consoleName)
        return recommendedCores.entries.find { 
            normalizeSystemName(it.key) == normalizedInput 
        }?.value
    }
    
    /**
     * Check if a core is recommended for a console
     */
    fun isRecommendedCore(consoleName: String, coreId: String): Boolean {
        return getRecommendedCore(consoleName) == coreId
    }

    /**
     * Check if a core is officially supported/known by the app
     */
    fun isCoreSupported(coreId: String): Boolean {
        return coreDisplayNames.containsKey(coreId)
    }

    /**
     * Get ALL consoles/playlists associated with a core.
     * Crucial for multi-system cores like mGBA (GB/GBC/GBA) or PCE (HuCard/CD).
     */
    fun getConsolesForCore(coreId: String): List<String> {
        val id = coreId.lowercase()
        return consoleToCoreMappings.entries.filter { entry ->
            entry.value.any { it.lowercase() == id }
        }.map { it.key }
    }

    /**
     * Get the first console/playlist name associated with a core (Legacy support)
     */
    fun getConsoleForCore(coreId: String): String? {
        return getConsolesForCore(coreId).firstOrNull()
    }

    /**
     * Get all registered console names for fuzzy matching
     */
    fun getConsoleNames(): Set<String> {
        return consoleToCoreMappings.keys
    }

    /**
     * Determine CoreType from console name or core ID
     */
    fun getCoreType(coreId: String, systemName: String?, category: String): CoreType {
        val id = coreId.lowercase()
        val sysName = systemName ?: ""
        val cat = category.lowercase()

        // 1. Utility check
        if (cat.contains("utility") || cat.contains("test") || id.contains("benchmark")) {
            return CoreType.UTILITY
        }

        // 2. Engine check
        if (cat.contains("game engine") || cat.contains("game") || 
            id.contains("engine") || id.contains("quake") || id.contains("doom") || id.contains("scummvm")) {
            return CoreType.ENGINE
        }

        // 3. Arcade check
        val arcadeKeywords = listOf("mame", "fbneo", "fba", "fbalpha", "cps", "neogeo", "arcade", "finalburn", "dataeast", "konami", "taito", "namco", "midway", "technos", "irem", "cinematronics", "leland", "eolith", "sammy", "kaneko")
        if (arcadeKeywords.any { sysName.contains(it, ignoreCase = true) } || 
            arcadeKeywords.any { id.contains(it) }) {
            return CoreType.ARCADE
        }

        // 4. Handheld check
        val handheldSystems = setOf(
            "Nintendo - Game Boy",
            "Nintendo - Game Boy Advance",
            "Nintendo - Game Boy Color",
            "Nintendo - Nintendo DS",
            "Sega - Game Gear",
            "Sony - PlayStation Portable",
            "Atari - Lynx",
            "Bandai - WonderSwan",
            "Bandai - WonderSwan Color",
            "SNK - Neo Geo Pocket",
            "SNK - Neo Geo Pocket Color"
        )
        val handheldKeywords = listOf("game boy", "gba", "gbc", "handheld", "psp", "wonderswan", "pocket", "gear", "lynx", "ngp", "ds")
        
        if (handheldSystems.contains(sysName) || 
            handheldKeywords.any { sysName.contains(it, ignoreCase = true) } || 
            handheldKeywords.any { id.contains(it) }) {
            return CoreType.HANDHELD
        }

        // Default to Console
        return CoreType.CONSOLE
    }
}
