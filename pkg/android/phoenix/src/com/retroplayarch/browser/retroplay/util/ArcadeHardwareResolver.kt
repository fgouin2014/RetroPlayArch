package com.retroplayarch.browser.retroplay.util

import java.io.File

/**
 * ArcadeHardwareResolver - Utility to identify the specific hardware board of an arcade ROM.
 * 
 * Optimized for PHOENIX V42 to allow the 2-column Dashboard layout for Hardware Boards.
 */
object ArcadeHardwareResolver {

    private val CPS1_ROMS = setOf(
        "1941", "mercs", "sf2", "sf2ce", "sf2hf", "daimaka", "strider", "punisher", 
        "wof", "slammast", "dino", "kod", "qad", "varth", "ghouls", "willow", "ffight", 
        "area88", "mvp", "unsquad", "knights", "cawing", "pangrev", "sfzch", "sfzb", "sfzjr",
        "cadillacs", "captain", "msword", "knights", "sf2j", "sf2ua", "forgottn"
    )

    private val CPS2_ROMS = setOf(
        "sfa", "sfa2", "sfa3", "sfz", "sfz2", "sfz3", "msh", "mshvsf", "mvsc", "vhunt", 
        "vsav", "vsav2", "vamp", "progear", "gigawing", "marsmatrix", "19xx", "1944", 
        "ddsom", "ddtod", "avsp", "xmen", "xmcotr", "sgemf", "hsf2", "ringdest", 
        "supergem", "gemfight", "cybots", "nwars", "pzloop2", "batman", "jproject",
        "dstlk", "ecofghtr"
    )

    private val CPS3_ROMS = setOf(
        "sfiii", "sfiii2", "sfiii3", "redearth", "jojo", "jojoba", "warzard"
    )

    private val PGM_ROMS = setOf(
        "kov", "kov2", "orlegend", "martymag", "ket", "theglad", "dwpc", "puzzli2", "svg",
        "dandrd", "drgw2", "killbld"
    )

    private val NAOMI_ROMS = setOf(
        "capsnk", "capsnk2", "cvs", "cvs2", "gundam", "ikaruga", "monkeyba", 
        "pbuyo", "slashout", "ggx", "mvc2", "pstone", "pstone2", "mamonoro",
        "spawn", "sfz3ugd", "viruaon"
    )
    
    private val MODEL2_ROMS = setOf(
        "daytona", "vf2", "vdans", "srally", "copra", "manxtt", "vcop", "vcop2", "von",
        "dynamit", "gunblade", "lastbron", "skytgt"
    )
    
    private val MODEL3_ROMS = setOf(
        "scud", "vf3", "daytona2", "srally2", "spikeout", "magtruck", "lostwsga"
    )

    private val NEOGEO_PREFIXES = setOf(
        "mslug", "kof", "samsho", "fatfur", "rbff", "lastblad", "aof", "bstars", "stakwin",
        "sengoku", "garou", "whp", "wh2", "wh1", "wjammers", "puzzledp"
    )

    private val NEOGEO_EXACT = setOf(
        "maglord", "turfmast", "nam1975", "viewpoin", "svc", "kof2002", 
        "marvland", "overtop", "pulstar", "blazstar", "doubledr", "matrime", "pgoal", 
        "ssideki", "shocktro", "spinmast", "windj", "zupapa"
    )
    
    private val MIDWAY_ROMS = setOf(
        "mk", "mk2", "mk3", "umk3", "nbajam", "nbajamte", "kinst", "kinst2", "wwfmania",
        "revx", "t2", "cruisn"
    )
    
    private val KONAMI_ROMS = setOf(
        "tmnt", "simpsons", "xmen", "sunset", "mystwarr", "metamorp", "moomesa", "bucky",
        "vendetta", "viostorm", "btlac", "gradius", "parodius", "salmndr"
    )
    
    private val TAITO_ROMS = setOf(
        "arkanoid", "bubble", "bubbleb", "darius", "darius2", "dariusgx", "rayforce", 
        "raystorm", "liquidk", "puzzbob", "qzshowiv", "spaceinv", "rastan", "rainbow", 
        "volfied"
    )
    
    private val IREM_ROMS = setOf(
        "rtype", "rtype2", "rleo", "gallop", "gunforce", "gnforce2", "nbbatman", 
        "imgfight", "vigilant", "kungfum"
    )
    
    private val TECHNOS_ROMS = setOf(
        "ddragon", "ddragon2", "ddragon3", "kuniokun", "nekketsu", "shadoww", "combath"
    )
    
    private val TOAPLAN_ROMS = setOf(
        "truxton", "truxton2", "slapfigh", "fireshrk", "outzone", "snowbros", "batsugun", "dogyuun"
    )
    
    private val ATARI_ROMS = setOf(
        "gauntlet", "gaunt2", "marble", "paperboy", "centiped", "milliped", "missile", "asteroid"
    )

    private val DECO_ROMS = setOf(
        "btime", "cobracom", "crude", "drgngun", "edrandy", "karnov", "robocop", 
        "robocop2", "slyspy", "vaportra"
    )
    
    private val CASINO_KEYWORDS = setOf(
        "poker", "pkr", "slot", "pk_", "pkr_", "gold", "fruit", "bet", "bingo", "jackpot", 
        "blackjack", "hanafuda", "pachinko", "shogi", "cards", "gambling", "dating", 
        "card battle", "card game", "board", "maj", "mah", "shanghai"
    )
    
    private val PUZZLE_KEYWORDS = setOf(
        "puzzle", "crossword", "mini games", "quiz"
    )

    private val IT_PREFIXES = setOf(
        "gt", "gt97", "gt98", "gt99", "gt2k", "gtclassic", "bowl", "shuffles", "its"
    )
    
    private val NINTENDO_PREFIXES = setOf(
        "pc_", "vs_", "nss_", "sys_", "playchoice", "supersystem"
    )

    fun resolve(romName: String, manufacturer: String?, fullTitle: String? = null, genre: String? = null): String? {
        val cleanRom = romName.lowercase().trim().substringBefore(".").substringBefore(" (")
        val cleanMan = manufacturer?.lowercase() ?: ""
        val cleanTitle = fullTitle?.lowercase() ?: ""
        val cleanGenre = genre?.lowercase() ?: ""

        // 0. High Priority Rescue for Orphans (Genre-Aware)
        if (CASINO_KEYWORDS.any { cleanRom.startsWith(it) || cleanTitle.contains(it) || cleanGenre.contains(it) } || 
            cleanRom.contains("[bet]", ignoreCase = true) || 
            cleanTitle.contains("[bet]", ignoreCase = true) ||
            cleanTitle.contains("mahjong", ignoreCase = true) ||
            cleanGenre.contains("societe asiatique")) {
            return "Casino"
        }
        
        if (PUZZLE_KEYWORDS.any { cleanRom.startsWith(it) || cleanTitle.contains(it) || cleanGenre.contains(it) }) {
            return "Puzzle"
        }
        
        if (IT_PREFIXES.any { cleanRom.startsWith(it) } || 
            cleanMan.contains("incredible technologies") ||
            cleanTitle.contains("golden tee", ignoreCase = true)) {
            return "Incredible Technologies"
        }
        
        if (NINTENDO_PREFIXES.any { cleanRom.startsWith(it) } || 
            cleanMan.contains("nintendo") ||
            cleanTitle.contains("playchoice", ignoreCase = true) ||
            cleanTitle.contains("vs. system", ignoreCase = true) ||
            cleanTitle.contains("nintendo boss", ignoreCase = true) ||
            cleanTitle.contains("nintendo super system", ignoreCase = true)) {
            return "Nintendo Arcade"
        }

        // 1. Capcom Play System (CPS)
        if (cleanMan.contains("capcom")) {
            if (CPS3_ROMS.any { cleanRom.startsWith(it) }) return "Capcom CPS-3"
            if (CPS2_ROMS.any { cleanRom.startsWith(it) }) return "Capcom CPS-2"
            if (CPS1_ROMS.any { cleanRom.startsWith(it) }) return "Capcom CPS-1"
        }

        // 2. SNK Neo-Geo
        if (cleanMan.contains("snk") || cleanMan.contains("neo geo") || cleanMan.contains("neogeo")) {
            if (NEOGEO_EXACT.contains(cleanRom)) return "SNK Neo-Geo MVS"
            if (NEOGEO_PREFIXES.any { cleanRom.startsWith(it) }) return "SNK Neo-Geo MVS"
        }

        // 3. PGM (PolyGame Master)
        if (PGM_ROMS.any { cleanRom.startsWith(it) } || cleanMan.contains("igs")) {
            return "IGS PGM"
        }

        // 4. SEGA Ecosystem
        if (cleanMan.contains("sega")) {
            if (MODEL3_ROMS.any { cleanRom.startsWith(it) }) return "Sega MODEL 3"
            if (MODEL2_ROMS.any { cleanRom.startsWith(it) }) return "Sega MODEL 2"
            if (NAOMI_ROMS.any { cleanRom.startsWith(it) }) return "Sega NAOMI"
            if (cleanRom.startsWith("st-v") || cleanRom.startsWith("stv")) return "Sega ST-V"
        }
        
        // 5. Midway / Williams
        if (cleanMan.contains("midway") || cleanMan.contains("williams")) {
            if (MIDWAY_ROMS.any { cleanRom.startsWith(it) }) return "Midway"
        }
        
        // 6. Konami
        if (cleanMan.contains("konami")) {
            if (KONAMI_ROMS.any { cleanRom.startsWith(it) }) return "Konami"
        }
        
        // 7. Taito
        if (cleanMan.contains("taito")) {
            if (TAITO_ROMS.any { cleanRom.startsWith(it) }) return "Taito"
        }
        
        // 8. Irem
        if (cleanMan.contains("irem")) {
            if (IREM_ROMS.any { cleanRom.startsWith(it) }) return "Irem"
        }
        
        // 9. Technos
        if (cleanMan.contains("technos")) {
            if (TECHNOS_ROMS.any { cleanRom.startsWith(it) }) return "Technos"
        }
        
        // 10. Toaplan
        if (cleanMan.contains("toaplan")) {
            if (TOAPLAN_ROMS.any { cleanRom.startsWith(it) }) return "Toaplan"
        }
        
        // 11. Atari
        if (cleanMan.contains("atari")) {
            if (ATARI_ROMS.any { cleanRom.startsWith(it) }) return "Atari"
        }
        
        // 12. Data East
        if (cleanMan.contains("data east")) {
            if (DECO_ROMS.any { cleanRom.startsWith(it) }) return "Data East"
        }

        // 13. NAMCO
        if (cleanMan.contains("namco")) {
            if (cleanRom.startsWith("tekken")) return "Namco System 11/12"
            if (cleanRom.startsWith("soulcal")) return "Namco System 12"
            if (cleanRom.startsWith("ridge")) return "Namco System 22"
        }

        return null
    }

    /**
     * PHOENIX V42 (Layout Engine): Dashboard Categorization Helper
     * Identifies if a system/manufacturer name should be promoted to the "Board" (2-column) section.
     */
    fun isBoard(name: String): Boolean {
        if (name.isEmpty()) return false
        val n = name.lowercase().trim()
        return n.contains("cps", ignoreCase = true) || 
               n.contains("neo-geo", ignoreCase = true) || 
               n.contains("naomi", ignoreCase = true) || 
               n.contains("system ", ignoreCase = true) ||
               n.contains("pgm", ignoreCase = true) ||
               n.contains("st-v", ignoreCase = true) ||
               n.contains("model 2", ignoreCase = true) ||
               n.contains("model 3", ignoreCase = true) ||
               // Elevated Major Brands (For 2-column high-priority layout)
               n == "capcom" || n == "sega" || n == "snk" || n == "namco" || 
               n == "midway" || n == "konami" || n == "taito" || n == "cave" ||
               n == "irem" || n == "technos" || n == "toaplan" || n == "atari" || n == "data east" ||
               // Rescued Platforms
               n == "casino" || n == "incredible technologies" || n == "nintendo arcade" || n == "puzzle"
    }
}
