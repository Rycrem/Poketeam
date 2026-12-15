package io.github.rycrem.poketeam.core.model

/** Pokémon tel que vu par l'UI, indépendamment du format de save. */
data class PokemonData(
    val pid: Long,
    val species: Int,
    val form: Int = 0,
    val nickname: String = "",
    val isNicknamed: Boolean = false,
    val level: Int = 1,
    val exp: Long = 0,
    val heldItem: Int = 0,
    val ability: Int = 0,
    val friendship: Int = 0,
    /** PV, Atq, Déf, Vit, AtqSpé, DéfSpé. */
    val ivs: List<Int> = List(6) { 0 },
    val evs: List<Int> = List(6) { 0 },
    val moves: List<Int> = List(4) { 0 },
    val pp: List<Int> = List(4) { 0 },
    val ppUps: List<Int> = List(4) { 0 },
    val isEgg: Boolean = false,
    /** 0 mâle, 1 femelle, 2 asexué. */
    val gender: Int = 0,
    val otName: String = "",
    val otGender: Int = 0,
    val tid: Int = 0,
    val sid: Int = 0,
    val metLocation: Int = 0,
    val metLevel: Int = 0,
    val ball: Int = 4,
    /** Stats de combat stockées (équipe seulement). */
    val storedStats: List<Int>? = null,
    val currentHp: Int? = null,
    /** Octets déchiffrés d'origine (conservés pour ne rien perdre à la réécriture). */
    val raw: RawBytes? = null,
) {
    val nature: Int get() = (pid % 25).toInt()
    val isShiny: Boolean get() = isShiny(pid, tid, sid)
    val isEmpty: Boolean get() = species == 0

    companion object {
        fun isShiny(pid: Long, tid: Int, sid: Int): Boolean =
            ((tid xor sid xor (pid ushr 16).toInt() xor (pid and 0xFFFF).toInt()) and 0xFFFF) < 8
    }
}

/** Tableau d'octets avec égalité par contenu. */
class RawBytes(bytes: ByteArray) {
    private val data = bytes.copyOf()
    fun bytes(): ByteArray = data.copyOf()
    override fun equals(other: Any?) = other is RawBytes && other.data.contentEquals(data)
    override fun hashCode() = data.contentHashCode()
}

data class TrainerInfo(
    val name: String,
    val tid: Int,
    val sid: Int,
    val money: Long,
    /** Bitfield des badges. */
    val badges: Int,
    val playHours: Int,
    val playMinutes: Int,
    val playSeconds: Int,
    val male: Boolean = true,
) {
    val badgeCount: Int get() = Integer.bitCount(badges)
}

/** Contenu d'une save, éditable (copie immuable). */
data class SaveState(
    val trainer: TrainerInfo,
    val party: List<PokemonData>,
    /** boxes[b][slot], null = case vide. */
    val boxes: List<List<PokemonData?>>,
    val caught: Set<Int>,
    val seen: Set<Int>,
)

data class SaveIntegrity(
    val checksumsValid: Boolean,
    val details: List<String>,
)
