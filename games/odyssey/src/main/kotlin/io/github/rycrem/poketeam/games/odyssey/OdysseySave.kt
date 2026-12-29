package io.github.rycrem.poketeam.games.odyssey

import io.github.rycrem.poketeam.core.edit.PokemonEditing
import io.github.rycrem.poketeam.core.game.LoadedSave
import io.github.rycrem.poketeam.core.game.SaveFormatException
import io.github.rycrem.poketeam.core.game.SaveParser
import io.github.rycrem.poketeam.core.game.SaveWriter
import io.github.rycrem.poketeam.core.io.put16
import io.github.rycrem.poketeam.core.io.put32
import io.github.rycrem.poketeam.core.io.put8
import io.github.rycrem.poketeam.core.io.u16
import io.github.rycrem.poketeam.core.io.u32
import io.github.rycrem.poketeam.core.io.u8
import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.core.model.PokemonData
import io.github.rycrem.poketeam.core.model.RawBytes
import io.github.rycrem.poketeam.core.model.SaveIntegrity
import io.github.rycrem.poketeam.core.model.SaveState
import io.github.rycrem.poketeam.core.model.TrainerInfo
import io.github.rycrem.poketeam.core.text.Gen3Charset
import kotlin.random.Random
import io.github.rycrem.poketeam.games.odyssey.OdysseyLayout as L
import io.github.rycrem.poketeam.games.odyssey.OdysseyPokemonCodec as Codec

/** Une des deux copies de la save : [sectors] donne la position dans le fichier de chaque secteur 0 à 13. */
class SaveCopy(private val b: ByteArray, private val sectors: List<Int>) {
    val counter: Long get() = b.u32(sectors[0] + L.SECTOR_COUNTER)
    val isValid: Boolean get() = sectors.indices.all { b.u16(sectors[it] + L.SECTOR_CHECKSUM) == checksum(it) }

    /** Vue continue sur les données d'une suite de secteurs. */
    inner class Block(private val first: Int) {
        private fun position(o: Int) = sectors[first + o / L.SECTOR_DATA] + o % L.SECTOR_DATA
        fun read(o: Int, length: Int) = ByteArray(length) { b[position(o + it)] }
        fun write(o: Int, bytes: ByteArray) = bytes.forEachIndexed { i, v -> b[position(o + i)] = v }
        fun u8(o: Int) = read(o, 1).u8(0)
        fun u16(o: Int) = read(o, 2).u16(0)
        fun u32(o: Int) = read(o, 4).u32(0)
        fun put8(o: Int, v: Int) = write(o, ByteArray(1).also { it.put8(0, v) })
        fun put16(o: Int, v: Int) = write(o, ByteArray(2).also { it.put16(0, v) })
        fun put32(o: Int, v: Long) = write(o, ByteArray(4).also { it.put32(0, v) })
    }

    val player = Block(0)
    val world = Block(1)
    val storage = Block(5)

    private fun checksum(id: Int): Int {
        var sum = 0L
        for (o in 0 until L.SECTOR_SIZES[id] step 4) sum += b.u32(sectors[id] + o)
        sum = sum and 0xFFFFFFFFL
        return (((sum ushr 16) + sum) and 0xFFFF).toInt()
    }

    fun updateChecksums() = sectors.indices.forEach { b.put16(sectors[it] + L.SECTOR_CHECKSUM, checksum(it)) }

    companion object {
        /** Copie [index] (0 ou 1) du fichier, ou null si elle est vide ou incomplète. */
        fun find(b: ByteArray, index: Int): SaveCopy? {
            val sectors = MutableList(L.SECTOR_COUNT) { -1 }
            for (i in 0 until L.SECTOR_COUNT) {
                val o = (index * L.SECTOR_COUNT + i) * L.SECTOR_SIZE
                val id = b.u16(o + L.SECTOR_ID)
                if (b.u32(o + L.SECTOR_SIGNATURE) == L.SIGNATURE && id < L.SECTOR_COUNT) sectors[id] = o
            }
            return if (-1 in sectors) null else SaveCopy(b, sectors)
        }

        /** Copie la plus récente, en préférant une copie dont les checksums sont justes. */
        fun latest(b: ByteArray): SaveCopy? =
            listOfNotNull(find(b, 0), find(b, 1)).maxWithOrNull(compareBy({ it.isValid }, { it.counter }))
    }
}

object OdysseySaveFormat {
    private val STATE_EXTENSIONS = Regex(""".*\.(ss\d*|sgm|state\w*|st\d*|svs|sps)$""", RegexOption.IGNORE_CASE)

    fun parse(bytes: ByteArray, fileName: String?, game: GameData): LoadedSave {
        if (fileName != null && STATE_EXTENSIONS.matches(fileName)) {
            throw SaveFormatException("Ce fichier est une sauvegarde d'état d'émulateur. Il faut une sauvegarde faite dans le jeu (.sav ou .srm).")
        }
        if (bytes.size < L.SAVE_SIZE) {
            throw SaveFormatException("Taille inattendue (${bytes.size} octets) : une save de Pokémon Odyssey fait 128 Ko.")
        }
        val copy = SaveCopy.latest(bytes)
            ?: throw SaveFormatException("Aucune sauvegarde trouvée dans ce fichier : sauvegardez au moins une fois dans le jeu.")
        val details = ArrayList<String>()
        val valid = copy.isValid
        if (!valid) details += "Checksum d'un secteur de la save invalide."
        val player = copy.player
        val world = copy.world
        val partyCount = world.u8(L.PARTY_COUNT).coerceIn(0, 6)
        val party = (0 until partyCount).mapNotNull { Codec.decode(world.read(L.PARTY + it * Codec.PARTY_BYTES, Codec.PARTY_BYTES), game) }
        val boxes = List(L.BOX_COUNT) { box -> List(L.BOX_SIZE) { slot -> Codec.decode(copy.storage.read(boxOffset(box, slot), Codec.BOX_BYTES), game) } }
        fun dex(o: Int): Set<Int> {
            val bits = player.read(o, L.DEX_BYTES)
            return game.species.indices.drop(1).filter { sp ->
                val n = game.dexNumbers[sp] - 1
                (bits.u8(n / 8) shr (n % 8)) and 1 == 1
            }.toSet()
        }
        val trainer = TrainerInfo(
            name = Gen3Charset.decode(player.read(L.NAME, 8), 0, 8),
            tid = player.u16(L.TID),
            sid = player.u16(L.SID),
            money = world.u32(L.MONEY) xor player.u32(L.SECURITY_KEY),
            badges = world.u8(L.BADGES),
            playHours = player.u16(L.HOURS),
            playMinutes = player.u8(L.MINUTES),
            playSeconds = player.u8(L.SECONDS),
            male = player.u8(L.GENDER) == 0,
        )
        return LoadedSave(
            state = SaveState(trainer, party, boxes, dex(L.DEX_CAUGHT), dex(L.DEX_SEEN)),
            integrity = SaveIntegrity(valid, details),
            originalBytes = bytes.copyOf(),
            format = "odyssey",
        )
    }

    private fun boxOffset(box: Int, slot: Int) = L.BOXES + (box * L.BOX_SIZE + slot) * Codec.BOX_BYTES

    fun write(original: LoadedSave, edited: SaveState, game: GameData): ByteArray {
        check(original.integrity.checksumsValid) { "La save d'origine a des checksums invalides : écriture refusée." }
        require(edited.party.size in 1..6) { "L'équipe doit contenir de 1 à 6 Pokémon" }
        val out = original.originalBytes.copyOf()
        val copy = SaveCopy.latest(out)!!
        val player = copy.player
        val world = copy.world
        val before = original.state

        val t = edited.trainer
        if (t.name != before.trainer.name) player.write(L.NAME, Gen3Charset.encode(t.name.take(7), 8))
        if (t.money != before.trainer.money) world.put32(L.MONEY, t.money.coerceIn(0, L.MAX_MONEY) xor player.u32(L.SECURITY_KEY))
        if (t.badges != before.trainer.badges) world.put8(L.BADGES, t.badges)
        if (t.playHours != before.trainer.playHours) player.put16(L.HOURS, t.playHours.coerceIn(0, 999))
        if (t.playMinutes != before.trainer.playMinutes) player.put8(L.MINUTES, t.playMinutes.coerceIn(0, 59))
        if (t.playSeconds != before.trainer.playSeconds) player.put8(L.SECONDS, t.playSeconds.coerceIn(0, 59))

        if (edited.party != before.party) {
            world.put8(L.PARTY_COUNT, edited.party.size)
            for (i in 0 until 6) {
                val p = edited.party.getOrNull(i)
                if (p != null && p == before.party.getOrNull(i)) continue
                world.write(L.PARTY + i * Codec.PARTY_BYTES, if (p == null) ByteArray(Codec.PARTY_BYTES) else Codec.encode(p, true, game))
            }
        }
        for (box in 0 until L.BOX_COUNT) for (slot in 0 until L.BOX_SIZE) {
            val p = edited.boxes[box][slot]
            if (p == before.boxes[box][slot]) continue
            copy.storage.write(boxOffset(box, slot), if (p == null) ByteArray(Codec.BOX_BYTES) else Codec.encode(p, false, game))
        }

        fun writeDex(block: SaveCopy.Block, o: Int, old: Set<Int>, new: Set<Int>) {
            for (sp in (old - new) + (new - old)) {
                val n = game.dexNumbers[sp] - 1
                val byte = block.u8(o + n / 8)
                val mask = 1 shl (n % 8)
                block.put8(o + n / 8, if (sp in new) byte or mask else byte and mask.inv())
            }
        }
        writeDex(player, L.DEX_CAUGHT, before.caught, edited.caught)
        // Le jeu garde trois exemplaires des Pokémon vus et les compare.
        writeDex(player, L.DEX_SEEN, before.seen, edited.seen)
        writeDex(world, L.DEX_SEEN_COPY_1, before.seen, edited.seen)
        writeDex(world, L.DEX_SEEN_COPY_2, before.seen, edited.seen)

        copy.updateChecksums()
        return out
    }

    fun newPokemon(species: Int, level: Int, trainer: TrainerInfo, game: GameData, random: Random = Random.Default): PokemonData {
        val sp = game.species[species]
        val slot = if (sp.abilities[1] != 0) random.nextInt(2) else 0
        var pid = (random.nextInt(0x10000).toLong() shl 16) or (random.nextInt(0x10000).toLong() and 0xFFFE) or slot.toLong()
        while (PokemonData.isShiny(pid, trainer.tid, trainer.sid)) pid = pid xor 0x10000L
        val known = sp.levelMoves.filter { it.level <= level }.map { it.move }.distinct().takeLast(4)
        val moves = List(4) { known.getOrElse(it) { 0 } }
        val base = PokemonData(
            pid = pid,
            species = species,
            nickname = sp.name,
            ability = sp.abilities[slot],
            friendship = sp.baseFriendship,
            ivs = List(6) { random.nextInt(32) },
            moves = moves,
            pp = moves.map { game.moves[it].pp },
            otName = trainer.name,
            otGender = if (trainer.male) 0 else 1,
            tid = trainer.tid,
            sid = trainer.sid,
            metLevel = level,
            metLocation = L.FIRST_LOCATION,
            ball = 4,
            raw = RawBytes(Codec.blank()),
        )
        return PokemonEditing.withLevel(game, base, level)
    }
}

class OdysseySaveParser : SaveParser {
    override fun parse(bytes: ByteArray, fileName: String?, game: GameData): LoadedSave =
        OdysseySaveFormat.parse(bytes, fileName, game)
}

class OdysseySaveWriter : SaveWriter {
    override fun write(original: LoadedSave, edited: SaveState, game: GameData): ByteArray =
        OdysseySaveFormat.write(original, edited, game)

    override fun newPokemon(species: Int, level: Int, trainer: TrainerInfo, game: GameData): PokemonData =
        OdysseySaveFormat.newPokemon(species, level, trainer, game)

    override fun normalize(pokemon: PokemonData, inParty: Boolean, game: GameData): PokemonData =
        PokemonEditing.normalize(game, pokemon, inParty)

    override fun canEncode(text: String): Boolean = Gen3Charset.canEncode(text)

    override val boxCount: Int = L.BOX_COUNT
    override val boxSize: Int = L.BOX_SIZE
}
