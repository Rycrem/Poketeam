package io.github.rycrem.poketeam.core.game

import io.github.rycrem.poketeam.core.io.GameRom
import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.core.model.SaveIntegrity
import io.github.rycrem.poketeam.core.model.SaveState
import io.github.rycrem.poketeam.core.model.TrainerInfo
import io.github.rycrem.poketeam.core.model.PokemonData
import java.util.ServiceLoader

/** Étapes affichées sur l'écran de progression. */
enum class ExtractionStep(val label: String) {
    TEXTS("Textes"),
    POKEMON("Pokémon"),
    MOVES("Attaques"),
    ZONES("Zones"),
    TRAINERS("Dresseurs"),
    TYPES("Table des types"),
    ICONS("Icônes"),
}

fun interface ProgressListener {
    fun onProgress(step: ExtractionStep, fraction: Float)
}

/** Planche d'icônes ARGB (colonnes × lignes de cases de [cell] px). */
class IconSheet(val width: Int, val height: Int, val cell: Int, val columns: Int, val pixels: IntArray)

class ExtractionResult(val data: GameData, val icons: IconSheet?)

/**
 * Un jeu pris en charge. Chaque jeu est un module qui implémente cette interface et
 * s'enregistre via META-INF/services : ajouter un jeu ne touche pas l'UI.
 */
interface GameProfile {
    val id: String
    val displayName: String

    /** Score de détection (0 = pas ce jeu). Le profil au score le plus élevé l'emporte. */
    fun detect(rom: GameRom): Int

    fun extract(rom: GameRom, progress: ProgressListener = ProgressListener { _, _ -> }): ExtractionResult

    /** Lecture des saves (null si non prise en charge). */
    val saveParser: SaveParser?

    /** Capacité optionnelle d'écriture : l'éditeur n'est proposé que si elle existe. */
    val saveWriter: SaveWriter? get() = null
}

class SaveFormatException(message: String) : Exception(message)

/** Save chargée : contenu commun + octets d'origine (pour la réécriture). */
class LoadedSave(
    val state: SaveState,
    val integrity: SaveIntegrity,
    val originalBytes: ByteArray,
    val format: String,
)

interface SaveParser {
    /** @throws SaveFormatException si le fichier n'est pas une save du jeu (ex. sauvegarde d'état). */
    fun parse(bytes: ByteArray, fileName: String?, game: GameData): LoadedSave
}

interface SaveWriter {
    /** Produit les octets de la save modifiée. Doit lever une exception si l'écriture est impossible. */
    fun write(original: LoadedSave, edited: SaveState, game: GameData): ByteArray

    /** Crée un Pokémon neuf cohérent (OT/TID/SID du joueur, Poké Ball…). */
    fun newPokemon(species: Int, level: Int, trainer: TrainerInfo, game: GameData): PokemonData

    /** Applique les règles du format (PID, stats de combat…) à un Pokémon modifié. */
    fun normalize(pokemon: PokemonData, inParty: Boolean, game: GameData): PokemonData

    /** Vrai si le jeu sait afficher tous les caractères de [text] (noms et surnoms). */
    fun canEncode(text: String): Boolean

    val boxCount: Int
    val boxSize: Int
    val bagEditable: Boolean get() = false
}

object GameRegistry {
    val profiles: List<GameProfile> by lazy {
        ServiceLoader.load(GameProfile::class.java, GameProfile::class.java.classLoader).toList()
    }

    fun byId(id: String): GameProfile? = profiles.firstOrNull { it.id == id }

    /** Détecte le profil le plus adapté à la ROM, ou null si aucun ne la reconnaît. */
    fun detect(rom: GameRom, candidates: List<GameProfile> = profiles): GameProfile? =
        candidates.map { it to runCatching { it.detect(rom) }.getOrDefault(0) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }?.first
}
