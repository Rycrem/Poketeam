package io.github.rycrem.poketeam.ui.editor

import io.github.rycrem.poketeam.core.edit.BoxOperations
import io.github.rycrem.poketeam.core.edit.ChangeSummary
import io.github.rycrem.poketeam.core.edit.SaveEditSession
import io.github.rycrem.poketeam.core.edit.Slot
import io.github.rycrem.poketeam.core.game.LoadedSave
import io.github.rycrem.poketeam.core.game.SaveWriter
import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.core.model.PokemonData
import io.github.rycrem.poketeam.core.model.SaveState
import io.github.rycrem.poketeam.core.model.TrainerInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EditorUi(
    val state: SaveState,
    val canUndo: Boolean,
    val canRedo: Boolean,
    val modified: Boolean,
    val error: String? = null,
)

/** État de l'éditeur de save : session avec annuler/rétablir, opérations sur les boîtes. */
class EditorController(
    val game: GameData,
    val loaded: LoadedSave,
    val writer: SaveWriter,
    val readOnlyReason: String?,
) {
    private val session = SaveEditSession(loaded.state)
    private val _ui = MutableStateFlow(snapshot())
    val ui: StateFlow<EditorUi> = _ui.asStateFlow()

    val readOnly: Boolean get() = readOnlyReason != null

    private fun snapshot(error: String? = null) = EditorUi(session.current, session.canUndo, session.canRedo, session.isModified, error)

    private fun change(block: (SaveState) -> SaveState) {
        if (readOnly) return
        try {
            session.apply(block)
            _ui.value = snapshot()
        } catch (e: Exception) {
            _ui.value = snapshot(e.message ?: e.toString())
        }
    }

    fun clearError() { _ui.value = snapshot() }
    fun undo() { session.undo(); _ui.value = snapshot() }
    fun redo() { session.redo(); _ui.value = snapshot() }

    fun get(slot: Slot): PokemonData? = session.get(slot)

    private val normalize: (PokemonData, Boolean) -> PokemonData = { p, party -> writer.normalize(p, party, game) }

    fun updatePokemon(slot: Slot, p: PokemonData) = change { s -> SaveEditSession.put(s, slot, normalize(p, slot.isParty)) }
    fun updateTrainer(t: TrainerInfo) = change { s -> s.copy(trainer = t) }

    fun move(from: Slot, to: Slot) = change { BoxOperations.move(it, from, to, normalize) }
    fun copy(from: Slot, to: Slot) = change { BoxOperations.copy(it, from, to, normalize) }
    fun swap(a: Slot, b: Slot) = change { BoxOperations.swap(it, a, b, normalize) }
    fun delete(slot: Slot) = change { BoxOperations.delete(it, slot) }

    fun add(species: Int, level: Int, slot: Slot) = change { s ->
        BoxOperations.add(s, slot, writer.newPokemon(species, level, s.trainer, game), normalize)
    }

    fun setDex(species: Int, seen: Boolean, caught: Boolean) = change { s ->
        val c = if (caught) s.caught + species else s.caught - species
        val v = if (seen || caught) s.seen + species else s.seen - species
        s.copy(caught = c, seen = v)
    }

    fun setAllDex(seen: Boolean, caught: Boolean) = change { s ->
        val all = (1 until game.species.size).toSet()
        s.copy(
            seen = if (seen || caught) s.seen + all else emptySet(),
            caught = if (caught) s.caught + all else if (!seen) emptySet() else s.caught,
        )
    }

    fun summary(): List<String> = ChangeSummary.diff(game, loaded.state, session.current)
}
