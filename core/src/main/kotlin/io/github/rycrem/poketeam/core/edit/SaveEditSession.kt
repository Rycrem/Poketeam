package io.github.rycrem.poketeam.core.edit

import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.core.model.PokemonData
import io.github.rycrem.poketeam.core.model.SaveState

/** Emplacement d'un Pokémon : équipe (box = -1) ou boîte. */
data class Slot(val box: Int, val index: Int) {
    val isParty: Boolean get() = box < 0
    fun label(): String = if (isParty) "Équipe ${index + 1}" else "Boîte ${box + 1} · ${index + 1}"

    companion object { fun party(i: Int) = Slot(-1, i) }
}

/**
 * Session d'édition : annuler/rétablir tant que rien n'est enregistré, et résumé
 * des modifications (avant → après).
 */
class SaveEditSession(val original: SaveState) {
    private val undoStack = ArrayDeque<SaveState>()
    private val redoStack = ArrayDeque<SaveState>()
    var current: SaveState = original
        private set

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val isModified: Boolean get() = current != original

    fun apply(change: (SaveState) -> SaveState) {
        val next = change(current)
        if (next == current) return
        undoStack.addLast(current)
        if (undoStack.size > 200) undoStack.removeFirst()
        redoStack.clear()
        current = next
    }

    fun undo() { if (canUndo) { redoStack.addLast(current); current = undoStack.removeLast() } }
    fun redo() { if (canRedo) { undoStack.addLast(current); current = redoStack.removeLast() } }

    fun get(slot: Slot): PokemonData? =
        if (slot.isParty) current.party.getOrNull(slot.index) else current.boxes.getOrNull(slot.box)?.getOrNull(slot.index)

    companion object {
        fun put(state: SaveState, slot: Slot, p: PokemonData?): SaveState {
            return if (slot.isParty) {
                val party = state.party.toMutableList()
                when {
                    p == null -> if (slot.index < party.size) party.removeAt(slot.index)
                    slot.index < party.size -> party[slot.index] = p
                    else -> party.add(p)
                }
                state.copy(party = party)
            } else {
                val boxes = state.boxes.map { it.toMutableList() }
                boxes[slot.box][slot.index] = p
                state.copy(boxes = boxes)
            }
        }

        fun get(state: SaveState, slot: Slot): PokemonData? =
            if (slot.isParty) state.party.getOrNull(slot.index) else state.boxes.getOrNull(slot.box)?.getOrNull(slot.index)
    }
}

class BoxOperationException(message: String) : Exception(message)

/** Déplacer / copier / échanger / supprimer entre équipe et boîtes (équipe : 1 à 6 membres). */
object BoxOperations {
    const val MAX_PARTY = 6

    fun move(state: SaveState, from: Slot, to: Slot, normalize: (PokemonData, Boolean) -> PokemonData): SaveState {
        if (from == to) return state
        val a = SaveEditSession.get(state, from) ?: throw BoxOperationException("Emplacement source vide")
        val b = SaveEditSession.get(state, to)
        if (b != null) return swap(state, from, to, normalize)
        if (from.isParty && !to.isParty && state.party.size <= 1) throw BoxOperationException("L'équipe doit garder au moins un Pokémon")
        if (to.isParty && !from.isParty && state.party.size >= MAX_PARTY) throw BoxOperationException("L'équipe est pleine (6 Pokémon)")
        var s = state
        // Retirer d'abord la source (dans l'équipe, les suivants remontent)
        s = SaveEditSession.put(s, from, null)
        val target = if (to.isParty && from.isParty && to.index > from.index) Slot.party(to.index - 1) else to
        val fixedTarget = if (target.isParty) Slot.party(minOf(target.index, s.party.size)) else target
        return SaveEditSession.put(s, fixedTarget, normalize(a, fixedTarget.isParty))
    }

    fun copy(state: SaveState, from: Slot, to: Slot, normalize: (PokemonData, Boolean) -> PokemonData): SaveState {
        val a = SaveEditSession.get(state, from) ?: throw BoxOperationException("Emplacement source vide")
        if (to.isParty && SaveEditSession.get(state, to) == null && state.party.size >= MAX_PARTY) throw BoxOperationException("L'équipe est pleine (6 Pokémon)")
        val target = if (to.isParty) Slot.party(minOf(to.index, state.party.size)) else to
        return SaveEditSession.put(state, target, normalize(a, target.isParty))
    }

    fun swap(state: SaveState, a: Slot, b: Slot, normalize: (PokemonData, Boolean) -> PokemonData): SaveState {
        val pa = SaveEditSession.get(state, a) ?: throw BoxOperationException("Emplacement vide")
        val pb = SaveEditSession.get(state, b) ?: throw BoxOperationException("Emplacement vide")
        var s = SaveEditSession.put(state, a, normalize(pb, a.isParty))
        s = SaveEditSession.put(s, b, normalize(pa, b.isParty))
        return s
    }

    fun delete(state: SaveState, slot: Slot): SaveState {
        if (SaveEditSession.get(state, slot) == null) return state
        if (slot.isParty && state.party.size <= 1) throw BoxOperationException("L'équipe doit garder au moins un Pokémon")
        return SaveEditSession.put(state, slot, null)
    }

    fun add(state: SaveState, slot: Slot, p: PokemonData, normalize: (PokemonData, Boolean) -> PokemonData): SaveState {
        if (slot.isParty && state.party.size >= MAX_PARTY) throw BoxOperationException("L'équipe est pleine (6 Pokémon)")
        val target = if (slot.isParty) Slot.party(state.party.size) else slot
        return SaveEditSession.put(state, target, normalize(p, target.isParty))
    }

    fun firstEmptyBoxSlot(state: SaveState): Slot? {
        state.boxes.forEachIndexed { b, box -> box.forEachIndexed { i, p -> if (p == null) return Slot(b, i) } }
        return null
    }
}

/** Résumé lisible des différences entre deux états. */
object ChangeSummary {
    fun diff(game: GameData, before: SaveState, after: SaveState): List<String> {
        val out = ArrayList<String>()
        val t0 = before.trainer; val t1 = after.trainer
        if (t0.name != t1.name) out += "Nom du dresseur : ${t0.name} → ${t1.name}"
        if (t0.money != t1.money) out += "Argent : ${t0.money} → ${t1.money}"
        if (t0.badges != t1.badges) out += "Badges : ${t0.badgeCount} → ${t1.badgeCount}"
        if (t0.playHours != t1.playHours || t0.playMinutes != t1.playMinutes) out += "Temps de jeu : ${t0.playHours}h${t0.playMinutes} → ${t1.playHours}h${t1.playMinutes}"
        val maxParty = maxOf(before.party.size, after.party.size)
        for (i in 0 until maxParty) diffMon(game, "Équipe ${i + 1}", before.party.getOrNull(i), after.party.getOrNull(i), out)
        for (b in after.boxes.indices) for (i in after.boxes[b].indices) {
            diffMon(game, "Boîte ${b + 1} · ${i + 1}", before.boxes.getOrNull(b)?.getOrNull(i), after.boxes[b][i], out)
        }
        val newCaught = after.caught - before.caught; val lostCaught = before.caught - after.caught
        val newSeen = after.seen - before.seen; val lostSeen = before.seen - after.seen
        if (newCaught.isNotEmpty() || lostCaught.isNotEmpty()) out += "Pokédex capturés : ${before.caught.size} → ${after.caught.size}"
        if (newSeen.isNotEmpty() || lostSeen.isNotEmpty()) out += "Pokédex vus : ${before.seen.size} → ${after.seen.size}"
        return out
    }

    private fun diffMon(game: GameData, label: String, a: PokemonData?, b: PokemonData?, out: MutableList<String>) {
        if (a == b) return
        when {
            a == null && b != null -> out += "$label : (vide) → ${game.speciesName(b.species)} niv. ${b.level}"
            a != null && b == null -> out += "$label : ${game.speciesName(a.species)} → (vide)"
            a != null && b != null -> {
                val parts = ArrayList<String>()
                if (a.species != b.species) parts += "espèce ${game.speciesName(a.species)} → ${game.speciesName(b.species)}"
                if (a.form != b.form) parts += "forme ${a.form} → ${b.form}"
                if (a.nickname != b.nickname) parts += "surnom ${a.nickname} → ${b.nickname}"
                if (a.level != b.level) parts += "niveau ${a.level} → ${b.level}"
                if (a.nature != b.nature) parts += "nature ${game.natureName(a.nature)} → ${game.natureName(b.nature)}"
                if (a.isShiny != b.isShiny) parts += "chromatique ${a.isShiny} → ${b.isShiny}"
                if (a.ability != b.ability) parts += "talent ${game.abilityName(a.ability)} → ${game.abilityName(b.ability)}"
                if (a.heldItem != b.heldItem) parts += "objet ${game.itemName(a.heldItem)} → ${game.itemName(b.heldItem)}"
                if (a.moves != b.moves) parts += "attaques ${a.moves.joinToString("/") { game.moveName(it) }} → ${b.moves.joinToString("/") { game.moveName(it) }}"
                if (a.ivs != b.ivs) parts += "IV ${a.ivs.joinToString("/")} → ${b.ivs.joinToString("/")}"
                if (a.evs != b.evs) parts += "EV ${a.evs.joinToString("/")} → ${b.evs.joinToString("/")}"
                if (a.friendship != b.friendship) parts += "bonheur ${a.friendship} → ${b.friendship}"
                if (a.pp != b.pp || a.ppUps != b.ppUps) parts += "PP modifiés"
                if (a.pid != b.pid && parts.isEmpty()) parts += "PID modifié"
                if (parts.isEmpty()) parts += "stats recalculées"
                out += "$label (${game.speciesName(b.species)}) : ${parts.joinToString(", ")}"
            }
        }
    }
}
