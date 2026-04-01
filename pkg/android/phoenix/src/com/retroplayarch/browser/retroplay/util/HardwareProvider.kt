package com.retroplayarch.browser.retroplay.util

/**
 * PHOENIX Hardware Insights Provider.
 * Maps board names (from ArcadeHardwareResolver) or system names to technical specifications.
 */
object HardwareProvider {

    data class HardwareSpecs(
        val boardName: String,
        val cpu: String,
        val gpu: String = "N/A",
        val ram: String = "N/A",
        val sound: String = "N/A",
        val resolution: String = "N/A",
        val colors: String = "N/A"
    )

    private val specsMap = mapOf(
        "Capcom CPS-1" to HardwareSpecs(
            boardName = "Capcom Play System 1",
            cpu = "Motorola 68000 @ 10 MHz",
            sound = "Zilog Z80 @ 3.5 MHz + YM2151",
            resolution = "384 x 224",
            colors = "4096"
        ),
        "Capcom CPS-2" to HardwareSpecs(
            boardName = "Capcom Play System 2",
            cpu = "Motorola 68000 @ 16 MHz",
            sound = "Q-Sound (Z80 @ 8 MHz)",
            resolution = "384 x 224",
            colors = "32,768"
        ),
        "Capcom CPS-3" to HardwareSpecs(
            boardName = "Capcom Play System 3",
            cpu = "Hitachi SH-2 @ 25 MHz (Dual)",
            sound = "Custom 16-channel 8-bit Sample Player",
            resolution = "384 x 224",
            colors = "32,768"
        ),
        "SNK Neo-Geo MVS" to HardwareSpecs(
            boardName = "SNK Neo-Geo Multi Video System",
            cpu = "Motorola 68000 @ 12 MHz",
            sound = "Zilog Z80 @ 4 MHz + YM2610",
            resolution = "320 x 224",
            colors = "65,536"
        ),
        "Sega NAOMI" to HardwareSpecs(
            boardName = "Sega New Advertising Automatic Midway Interactive",
            cpu = "Hitachi SH-4 @ 200 MHz",
            gpu = "PowerVR 2 (CLX2) @ 100 MHz",
            ram = "32 MB Main, 16 MB Video",
            resolution = "640 x 480"
        ),
        "Sega ST-V" to HardwareSpecs(
            boardName = "Sega Titan Video",
            cpu = "Hitachi SH-2 @ 28.6 MHz (Dual)",
            gpu = "VDP1 + VDP2 (Saturn based)",
            ram = "2 MB Main, 1.5 MB Video",
            resolution = "704 x 480"
        ),
        "Sega MODEL 2" to HardwareSpecs(
            boardName = "Sega Model 2",
            cpu = "Intel i960 @ 25 MHz",
            gpu = "Fujitsu TGP DSP",
            resolution = "496 x 384"
        ),
        "Sega MODEL 3" to HardwareSpecs(
            boardName = "Sega Model 3",
            cpu = "IBM PowerPC 603ev @ 66/100/166 MHz",
            gpu = "Real3D/Lockheed Martin (Step 1/1.5/2)",
            resolution = "496 x 384"
        ),
        "IGS PGM" to HardwareSpecs(
            boardName = "PolyGame Master",
            cpu = "Motorola 68000 @ 20 MHz",
            sound = "Z80 + ICS2115 Wavetable",
            resolution = "448 x 224"
        ),
        "Namco System 11" to HardwareSpecs(
            boardName = "Namco System 11 (PS1 based)",
            cpu = "MIPS R3000A 32-bit @ 33.8 MHz",
            gpu = "Namco Custom",
            ram = "2 MB Main, 1 MB Video"
        ),
        "Namco System 12" to HardwareSpecs(
            boardName = "Namco System 12 (Enhanced PS1)",
            cpu = "MIPS R3000A 32-bit @ 48 MHz",
            gpu = "Namco Custom",
            ram = "2 MB Main, 1 MB Video"
        ),
        "Midway" to HardwareSpecs(
            boardName = "Midway T-Unit / Wolf Unit",
            cpu = "TMS34010 @ 40/50 MHz",
            resolution = "400 x 254"
        )
    )

    fun getSpecsForBoard(boardName: String?): HardwareSpecs? {
        if (boardName == null) return null
        return specsMap[boardName]
    }

    /**
     * Resolve specs based on System Name if it's a fixed-hardware platform.
     */
    fun getSpecsForSystem(systemName: String): HardwareSpecs? {
        return when (systemName) {
            "Nintendo - Super Nintendo Entertainment System" -> HardwareSpecs("SNES", "Ricoh 5A22 @ 3.58 MHz", "Ricoh PPU", "128 KB RAM", resolution = "256x224")
            "Nintendo - Nintendo Entertainment System" -> HardwareSpecs("NES", "Ricoh 2A03 @ 1.79 MHz", "Ricoh PPU", "2 KB RAM", resolution = "256x240")
            "Sony - PlayStation" -> HardwareSpecs("PlayStation", "MIPS R3000A @ 33.8 MHz", "Sony GPU", "2 MB RAM", resolution = "640x480")
            "Sega - Mega Drive - Genesis" -> HardwareSpecs("Genesis", "Motorola 68000 @ 7.6 MHz", "VDP", "64 KB RAM", resolution = "320x224")
            "Sega - Saturn" -> HardwareSpecs("Saturn", "Hitachi SH-2 @ 28.6 MHz (Dual)", "VDP1 + VDP2", "2 MB RAM", resolution = "704x480")
            "Nintendo - Nintendo 64" -> HardwareSpecs("N64", "NEC VR4300 @ 93.75 MHz", "SGI RCP @ 62.5 MHz", "4 MB RAM", resolution = "640x480")
            "Sega - Dreamcast" -> HardwareSpecs("Dreamcast", "Hitachi SH-4 @ 200 MHz", "PowerVR2 CLX2 @ 100 MHz", "16 MB RAM", resolution = "640x480")
            else -> specsMap[systemName]
        }
    }
}
