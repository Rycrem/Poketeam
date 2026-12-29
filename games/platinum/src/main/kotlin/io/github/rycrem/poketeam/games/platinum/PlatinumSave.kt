package io.github.rycrem.poketeam.games.platinum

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
import io.github.rycrem.poketeam.core.pkm.Gen4Crypto
import io.github.rycrem.poketeam.core.pkm.Gen4PokemonCodec
import io.github.rycrem.poketeam.core.save.Crc16
import io.github.rycrem.poketeam.core.text.Gen4Charset
import kotlin.random.Random
import io.github.rycrem.poketeam.games.platinum.PlatinumLayout as L

/** Un bloc (général ou stockage) dans l'une des deux copies. */
data class BlockRef(val start: Int, val size: Int) {
    val end: Int get() = start + size
    val dataSize: Int get() = size - L.FOOTER_SIZE
    fun counter(b: ByteArray): Long = b.u32(end - L.COUNTER_FROM_END)
    fun storedChecksum(b: ByteArray): Int = b.u16(end - 2)
    fun computedChecksum(b: ByteArray): Int = Crc16.ccitt(b, start, dataSize)
    fun isValid(b: ByteArray): Boolean = storedChecksum(b) == computedChecksum(b)
    fun updateChecksum(b: ByteArray) = b.put16(end - 2, computedChecksum(b))
}

object PlatinumSaveFormat {
    private val STATE_EXTENSIONS = Regex(""".*\.(ml\d*|dss|dst|ds\d|sgm|st\d*)$""", RegexOption.IGNORE_CASE)
    val codec = Gen4PokemonCodec(platinumMetLocation = true)

    fun general(copy: Int) = BlockRef(copy * L.COPY_OFFSET, L.GENERAL_SIZE)
    fun storage(copy: Int) = BlockRef(copy * L.COPY_OFFSET + L.STORAGE_OFFSET, L.STORAGE_SIZE)

    /** Copie la plus récente : on préfère une copie au checksum valide, puis le compteur le plus élevé. */
    fun pick(b: ByteArray, ref: (Int) -> BlockRef): BlockRef {
        val c = listOf(ref(0), ref(1))
        val valid = c.filter { it.isValid(b) && it.counter(b) != 0xFFFFFFFFL }
        val pool = valid.ifEmpty { c }
        return pool.maxBy { val v = it.counter(b); if (v == 0xFFFFFFFFL) -1L else v }
    }

    fun checkFile(bytes: ByteArray, fileName: String?) {
        if (fileName != null && STATE_EXTENSIONS.matches(fileName)) {
            throw SaveFormatException("Ce fichier est une sauvegarde d'état d'émulateur. Il faut une sauvegarde faite dans le jeu (.sav ou .dsv).")
        }
        if (bytes.size < L.SAVE_SIZE) {
            throw SaveFormatException("Taille inattendue (${bytes.size} octets) : une save Platine fait 512 Ko. S'agit-il d'une sauvegarde d'état ?")
        }
    }

    fun readString(b: ByteArray, o: Int, len: Int) = Gen4Charset.decode(IntArray(len) { b.u16(o + it * 2) })

    fun parse(bytes: ByteArray, fileName: String?, game: GameData?): LoadedSave {
        checkFile(bytes, fileName)
        val b = bytes
        val g = pick(b, ::general)
        val s = pick(b, ::storage)
        val details = ArrayList<String>()
        val gValid = g.isValid(b)
        val sValid = s.isValid(b)
        if (!gValid) details += "Checksum du bloc général invalide."
        if (!sValid) details += "Checksum du bloc de stockage invalide."
        val gs = g.start
        val partyCount = b.u8(gs + L.G_PARTY_COUNT).coerceIn(0, 6)
        if (partyCount == 0) details += "Aucun Pokémon dans l'équipe : est-ce bien une save Platine ?"
        val party = (0 until partyCount).mapNotNull { i ->
            val o = gs + L.G_PARTY + i * Gen4Crypto.PARTY_SIZE
            decodeMon(b.copyOfRange(o, o + Gen4Crypto.PARTY_SIZE), game, details, "Équipe ${i + 1}")
        }
        val boxBase = s.start + 4
        val boxes = (0 until L.BOX_COUNT).map { box ->
            (0 until L.BOX_SIZE).map { slot ->
                val o = boxBase + (box * L.BOX_SIZE + slot) * Gen4Crypto.BOX_SIZE
                val raw = b.copyOfRange(o, o + Gen4Crypto.BOX_SIZE)
                if (Gen4Crypto.isEmpty(raw)) null else decodeMon(raw, game, details, "Boîte ${box + 1} · ${slot + 1}")
            }
        }
        val dexOk = b.u32(gs + L.G_DEX_MAGIC) == L.DEX_MAGIC
        if (!dexOk) details += "Signature du Pokédex absente."
        fun bits(o: Int): Set<Int> = if (!dexOk) emptySet() else buildSet {
            for (i in 0 until L.DEX_BYTES * 8) if ((b.u8(gs + o + i / 8) shr (i % 8)) and 1 == 1) add(i + 1)
        }
        val trainer = TrainerInfo(
            name = readString(b, gs + L.G_NAME, 8),
            tid = b.u16(gs + L.G_TID),
            sid = b.u16(gs + L.G_SID),
            money = b.u32(gs + L.G_MONEY),
            badges = b.u8(gs + L.G_BADGES),
            playHours = b.u16(gs + L.G_HOURS),
            playMinutes = b.u8(gs + L.G_MINUTES),
            playSeconds = b.u8(gs + L.G_SECONDS),
            male = b.u8(gs + L.G_GENDER) == 0,
        )
        return LoadedSave(
            state = SaveState(trainer, party, boxes, bits(L.G_DEX_CAUGHT), bits(L.G_DEX_SEEN)),
            integrity = SaveIntegrity(gValid && sValid, details),
            originalBytes = bytes.copyOf(),
            format = "platinum",
        )
    }

    private fun decodeMon(raw: ByteArray, game: GameData?, details: MutableList<String>, where: String): PokemonData? {
        val dec = Gen4Crypto.decrypt(raw)
        if (!Gen4Crypto.isChecksumValid(dec)) {
            details += "$where : checksum du Pokémon invalide (ignoré)."
            return null
        }
        val p = codec.decode(dec, game)
        return if (p.species == 0) null else p
    }

    fun write(original: LoadedSave, edited: SaveState, game: GameData): ByteArray {
        if (!original.integrity.checksumsValid) throw IllegalStateException("La save d'origine a des checksums invalides : écriture refusée.")
        val out = original.originalBytes.copyOf()
        val g = pick(out, ::general)
        val s = pick(out, ::storage)
        val gs = g.start
        val before = original.state

        // Dresseur
        val t = edited.trainer
        if (t.name != before.trainer.name) {
            val codes = Gen4Charset.encode(t.name, 8)
            for (i in 0 until 8) out.put16(gs + L.G_NAME + i * 2, codes[i])
        }
        if (t.money != before.trainer.money) out.put32(gs + L.G_MONEY, t.money.coerceIn(0, L.MAX_MONEY))
        if (t.badges != before.trainer.badges) out.put8(gs + L.G_BADGES, t.badges and 0xFF)
        if (t.playHours != before.trainer.playHours) out.put16(gs + L.G_HOURS, t.playHours.coerceIn(0, 999))
        if (t.playMinutes != before.trainer.playMinutes) out.put8(gs + L.G_MINUTES, t.playMinutes.coerceIn(0, 59))
        if (t.playSeconds != before.trainer.playSeconds) out.put8(gs + L.G_SECONDS, t.playSeconds.coerceIn(0, 59))

        // Équipe
        require(edited.party.size in 1..6) { "L'équipe doit contenir de 1 à 6 Pokémon" }
        if (edited.party != before.party) {
            out.put8(gs + L.G_PARTY_COUNT, edited.party.size)
            for (i in 0 until 6) {
                val o = gs + L.G_PARTY + i * Gen4Crypto.PARTY_SIZE
                val p = edited.party.getOrNull(i)
                if (p == before.party.getOrNull(i) && i < before.party.size) continue
                val bytes = if (p == null) ByteArray(Gen4Crypto.PARTY_SIZE) else Gen4Crypto.encrypt(codec.encode(p, true))
                System.arraycopy(bytes, 0, out, o, bytes.size)
            }
        }

        // Pokédex
        fun writeBits(o: Int, old: Set<Int>, new: Set<Int>) {
            (old - new).forEach { sp -> setBit(out, gs + o, sp - 1, false) }
            (new - old).forEach { sp -> setBit(out, gs + o, sp - 1, true) }
        }
        if (edited.caught != before.caught || edited.seen != before.seen) {
            if (out.u32(gs + L.G_DEX_MAGIC) != L.DEX_MAGIC) throw IllegalStateException("Pokédex non initialisé dans cette save")
            writeBits(L.G_DEX_CAUGHT, before.caught, edited.caught)
            writeBits(L.G_DEX_SEEN, before.seen, edited.seen)
        }
        g.updateChecksum(out)

        // Boîtes
        val boxBase = s.start + 4
        var storageChanged = false
        for (box in 0 until L.BOX_COUNT) for (slot in 0 until L.BOX_SIZE) {
            val p = edited.boxes.getOrNull(box)?.getOrNull(slot)
            val old = before.boxes.getOrNull(box)?.getOrNull(slot)
            if (p == old) continue
            storageChanged = true
            val o = boxBase + (box * L.BOX_SIZE + slot) * Gen4Crypto.BOX_SIZE
            val bytes = if (p == null) ByteArray(Gen4Crypto.BOX_SIZE) else Gen4Crypto.encrypt(codec.encode(p, false))
            System.arraycopy(bytes, 0, out, o, bytes.size)
        }
        if (storageChanged) s.updateChecksum(out)
        return out
    }

    private fun setBit(b: ByteArray, base: Int, bit: Int, value: Boolean) {
        if (bit < 0 || bit >= L.DEX_BYTES * 8) return
        val o = base + bit / 8
        val mask = 1 shl (bit % 8)
        b[o] = (if (value) b.u8(o) or mask else b.u8(o) and mask.inv()).toByte()
    }

    fun newPokemon(species: Int, level: Int, trainer: TrainerInfo, game: GameData, random: Random = Random.Default): PokemonData {
        val sp = game.speciesForm(species, 0)
        val slot = random.nextInt(2)
        var pid = (random.nextInt(0x10000).toLong() shl 16) or (random.nextInt(0x10000).toLong() and 0xFFFE) or slot.toLong()
        while (PokemonData.isShiny(pid, trainer.tid, trainer.sid)) pid = pid xor 0x10000L
        val moves = sp.levelMoves.filter { it.level <= level }.map { it.move }.distinct().takeLast(4)
        val moveList = (moves + List(4) { 0 }).take(4)
        val raw = ByteArray(Gen4Crypto.BOX_SIZE)
        raw.put8(0x08 + 15, 2) // langue : anglais
        raw.put8(0x48 + 23, 12) // jeu d'origine : Platine
        val base = PokemonData(
            pid = pid,
            species = species,
            nickname = game.speciesName(species),
            isNicknamed = false,
            level = level,
            exp = 0,
            ability = sp.abilities.getOrElse(if (sp.abilities.getOrElse(1) { 0 } != 0) slot else 0) { 0 },
            friendship = sp.baseFriendship,
            ivs = List(6) { random.nextInt(32) },
            moves = moveList,
            pp = moveList.map { game.moves.getOrNull(it)?.pp ?: 0 },
            otName = trainer.name,
            otGender = if (trainer.male) 0 else 1,
            tid = trainer.tid,
            sid = trainer.sid,
            metLevel = level,
            ball = 4,
            raw = RawBytes(raw),
        )
        return PokemonEditing.withLevel(game, base, level)
    }
}

class PlatinumSaveParser : SaveParser {
    override fun parse(bytes: ByteArray, fileName: String?, game: GameData): LoadedSave =
        PlatinumSaveFormat.parse(bytes, fileName, game)
}

class PlatinumSaveWriter : SaveWriter {
    override fun write(original: LoadedSave, edited: SaveState, game: GameData): ByteArray =
        PlatinumSaveFormat.write(original, edited, game)

    override fun newPokemon(species: Int, level: Int, trainer: TrainerInfo, game: GameData): PokemonData =
        PlatinumSaveFormat.newPokemon(species, level, trainer, game)

    override fun normalize(pokemon: PokemonData, inParty: Boolean, game: GameData): PokemonData =
        PokemonEditing.normalize(game, pokemon, inParty)

    override fun canEncode(text: String): Boolean = Gen4Charset.canEncode(text)

    override val boxCount: Int = L.BOX_COUNT
    override val boxSize: Int = L.BOX_SIZE
    // Sac : offsets des poches non validés sur une save réelle → désactivé.
    override val bagEditable: Boolean = false
}
