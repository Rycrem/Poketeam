package io.github.rycrem.poketeam.games.platinum

import io.github.rycrem.poketeam.core.game.ExtractionResult
import io.github.rycrem.poketeam.core.game.GameProfile
import io.github.rycrem.poketeam.core.game.ProgressListener
import io.github.rycrem.poketeam.core.game.SaveParser
import io.github.rycrem.poketeam.core.game.SaveWriter
import io.github.rycrem.poketeam.core.io.GameRom
import io.github.rycrem.poketeam.core.nds.NdsRom
import io.github.rycrem.poketeam.core.text.Gen4Text

/** Base commune Platine : code jeu CPU* et présence des fichiers attendus. */
abstract class PlatinumBaseProfile : GameProfile {
    override val saveParser: SaveParser = PlatinumSaveParser()
    override val saveWriter: SaveWriter = PlatinumSaveWriter()

    protected fun isPlatinum(rom: GameRom): Boolean =
        rom is NdsRom && rom.gameCode.startsWith("CPU") &&
            rom.hasFile(PlatinumLayout.PERSONAL) && rom.hasFile(PlatinumLayout.MSG)

    protected fun typeNames(rom: NdsRom): List<String> = runCatching {
        Gen4Text.decode(rom.narc(PlatinumLayout.MSG).file(PlatinumLayout.TEXT_TYPES))
    }.getOrDefault(emptyList())

    override fun extract(rom: GameRom, progress: ProgressListener): ExtractionResult =
        PlatinumRomExtractor(rom as NdsRom, id, displayName).extract(progress)
}

/** Pokémon Platine (US, code CPUE). */
class PlatinumProfile : PlatinumBaseProfile() {
    override val id = "platinum"
    override val displayName = "Pokémon Platine"
    override fun detect(rom: GameRom): Int = when {
        !isPlatinum(rom) -> 0
        rom.gameCode == "CPUE" -> 10
        else -> 5
    }
}

/** Renegade Platinum : Platine US dont le type 9 (« ??? ») est remplacé par la Fée. */
class RenegadePlatinumProfile : PlatinumBaseProfile() {
    override val id = "renegade-platinum"
    override val displayName = "Pokémon Renegade Platinum"
    override fun detect(rom: GameRom): Int {
        if (rom !is NdsRom || !isPlatinum(rom)) return 0
        val fairy = typeNames(rom).getOrNull(9)?.trim()?.equals("FAIRY", ignoreCase = true) == true
        return if (fairy) 20 else 0
    }
}
