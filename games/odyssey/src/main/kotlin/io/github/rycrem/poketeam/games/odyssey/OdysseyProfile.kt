package io.github.rycrem.poketeam.games.odyssey

import io.github.rycrem.poketeam.core.game.ExtractionResult
import io.github.rycrem.poketeam.core.game.GameProfile
import io.github.rycrem.poketeam.core.game.ProgressListener
import io.github.rycrem.poketeam.core.game.SaveParser
import io.github.rycrem.poketeam.core.game.SaveWriter
import io.github.rycrem.poketeam.core.gba.GbaRom
import io.github.rycrem.poketeam.core.io.GameRom

/** Pokémon Odyssey (GBA) : hack de Rouge Feu US, reconnu à sa ville d'Etria et à son arbre Yggdrasil. */
class OdysseyProfile : GameProfile {
    override val id = "odyssey"
    override val displayName = "Pokémon Odyssey"
    override val saveParser: SaveParser = OdysseySaveParser()
    override val saveWriter: SaveWriter = OdysseySaveWriter()

    override fun detect(rom: GameRom): Int {
        if (rom !is GbaRom || rom.gameCode != "BPRE") return 0
        val locations = OdysseyRomExtractor(rom, id, displayName).locationNames()
        return if ("Etria" in locations && "Yggdrasil" in locations) 20 else 0
    }

    override fun extract(rom: GameRom, progress: ProgressListener): ExtractionResult =
        OdysseyRomExtractor(rom as GbaRom, id, displayName).extract(progress)
}
