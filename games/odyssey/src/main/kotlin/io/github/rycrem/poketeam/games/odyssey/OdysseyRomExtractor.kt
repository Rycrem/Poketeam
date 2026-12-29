package io.github.rycrem.poketeam.games.odyssey

import io.github.rycrem.poketeam.core.analysis.TypeChartFallback
import io.github.rycrem.poketeam.core.game.ExtractionResult
import io.github.rycrem.poketeam.core.game.ExtractionStep
import io.github.rycrem.poketeam.core.game.IconSheet
import io.github.rycrem.poketeam.core.game.ProgressListener
import io.github.rycrem.poketeam.core.gba.GbaRom
import io.github.rycrem.poketeam.core.io.s8
import io.github.rycrem.poketeam.core.io.u16
import io.github.rycrem.poketeam.core.io.u32
import io.github.rycrem.poketeam.core.io.u8
import io.github.rycrem.poketeam.core.model.Ability
import io.github.rycrem.poketeam.core.model.Encounter
import io.github.rycrem.poketeam.core.model.EncounterMethod
import io.github.rycrem.poketeam.core.model.Evolution
import io.github.rycrem.poketeam.core.model.GameData
import io.github.rycrem.poketeam.core.model.LevelMove
import io.github.rycrem.poketeam.core.model.Move
import io.github.rycrem.poketeam.core.model.Species
import io.github.rycrem.poketeam.core.model.SubZone
import io.github.rycrem.poketeam.core.model.Trainer
import io.github.rycrem.poketeam.core.model.TrainerPokemon
import io.github.rycrem.poketeam.core.model.TypeChart
import io.github.rycrem.poketeam.core.model.Zone
import io.github.rycrem.poketeam.core.text.Gen3Charset
import io.github.rycrem.poketeam.games.odyssey.OdysseyLayout as L

/** Extraction des données de la ROM de Pokémon Odyssey vers le modèle commun. */
class OdysseyRomExtractor(private val rom: GbaRom, private val profileId: String, private val gameName: String) {
    private val warnings = ArrayList<String>()

    private fun table(pointer: Int): Int =
        rom.pointer(pointer) ?: throw IllegalStateException("table introuvable dans la ROM (pointeur 0x${pointer.toString(16)})")

    private fun names(start: Int, count: Int, size: Int): List<String> {
        val b = rom.read(start, count * size)
        return List(count) { Gen3Charset.decode(b, it * size, size) }
    }

    private fun textAt(pointer: Int): String {
        val o = rom.pointer(pointer) ?: return ""
        return Gen3Charset.decode(rom.read(o, minOf(200L, rom.source.size - o).toInt()), 0, 200)
    }

    fun locationNames(): List<String> {
        val start = table(L.PTR_LOCATION_NAMES)
        return List(L.LOCATION_COUNT) { textAt(start + it * 4) }
    }

    fun extract(progress: ProgressListener): ExtractionResult {
        progress.onProgress(ExtractionStep.TEXTS, 0f)
        val speciesNames = names(table(L.PTR_SPECIES_NAMES), L.SPECIES_COUNT, 11)
        val moveNames = names(table(L.PTR_MOVE_NAMES), L.MAX_MOVES, 13).takeWhile { it.isNotEmpty() }
        val abilities = readAbilities()
        val itemTable = rom.read(table(L.PTR_ITEMS), L.ITEM_COUNT * 44)
        val items = List(L.ITEM_COUNT) { Gen3Charset.decode(itemTable, it * 44, 14) }
        val types = names(table(L.PTR_TYPE_NAMES), L.TYPE_COUNT, 7)
        val natures = table(L.PTR_NATURE_NAMES).let { t -> List(25) { textAt(t + it * 4) } }
        val locations = List(L.FIRST_LOCATION) { "Lieu $it" } + locationNames()
        progress.onProgress(ExtractionStep.TEXTS, 1f)

        progress.onProgress(ExtractionStep.POKEMON, 0f)
        val machines = rom.read(table(L.PTR_MACHINES), L.MACHINE_COUNT * 2).let { b -> List(L.MACHINE_COUNT) { b.u16(it * 2) } }
        val species = readSpecies(speciesNames, progress)
        val dex = rom.read(table(L.PTR_DEX_NUMBERS), (L.SPECIES_COUNT - 1) * 2)
        progress.onProgress(ExtractionStep.POKEMON, 1f)

        progress.onProgress(ExtractionStep.MOVES, 0f)
        val moves = readMoves(moveNames)
        progress.onProgress(ExtractionStep.MOVES, 1f)

        progress.onProgress(ExtractionStep.ZONES, 0f)
        val zones = runCatching { readZones(locations) }.getOrElse {
            warnings += "Zones de capture non extraites : ${it.message}"
            emptyList()
        }
        progress.onProgress(ExtractionStep.ZONES, 1f)

        progress.onProgress(ExtractionStep.TRAINERS, 0f)
        val trainers = runCatching { readTrainers(progress) }.getOrElse {
            warnings += "Dresseurs non extraits : ${it.message}"
            emptyList()
        }
        progress.onProgress(ExtractionStep.TRAINERS, 1f)

        progress.onProgress(ExtractionStep.TYPES, 0f)
        val romChart = runCatching { readTypeChart() }.getOrNull()
        if (romChart == null) warnings += "Table des types introuvable dans la ROM : table de la 6e génération utilisée à la place."
        progress.onProgress(ExtractionStep.TYPES, 1f)

        progress.onProgress(ExtractionStep.ICONS, 0f)
        val icons = runCatching { readIcons(progress) }.getOrElse { warnings += "Icônes non extraites : ${it.message}"; null }
        progress.onProgress(ExtractionStep.ICONS, 1f)

        val data = GameData(
            profileId = profileId,
            gameName = gameName,
            gameCode = rom.gameCode,
            types = types,
            typeChart = romChart ?: TypeChartFallback.build(TypeChartFallback.NAMES),
            typeChartFromRom = romChart != null,
            species = species,
            moves = moves,
            abilities = abilities,
            items = items,
            natures = natures,
            machines = machines,
            machineCountTm = L.TM_COUNT,
            locations = locations,
            zones = zones,
            trainers = trainers,
            gymLeaders = emptyList(), // pas d'arènes dans Odyssey
            hasIcons = icons != null,
            iconColumns = ICON_COLUMNS,
            iconSize = ICON_CELL,
            warnings = warnings.toList(),
            dexNumbers = listOf(0) + List(L.SPECIES_COUNT - 1) { dex.u16(it * 2) },
        )
        return ExtractionResult(data, icons)
    }

    private fun readAbilities(): List<Ability> {
        val names = names(table(L.PTR_ABILITY_NAMES), L.MAX_ABILITIES, 13)
        val descriptions = table(L.PTR_ABILITY_DESCRIPTIONS)
        return names.mapIndexed { i, n -> Ability(i, n, textAt(descriptions + i * 4)) }
    }

    private fun readSpecies(names: List<String>, progress: ProgressListener): List<Species> {
        val stats = rom.read(table(L.PTR_BASE_STATS), L.SPECIES_COUNT * 28)
        val evolutions = rom.read(table(L.PTR_EVOLUTIONS), L.SPECIES_COUNT * 40)
        val compat = rom.read(table(L.PTR_MACHINE_COMPAT), L.SPECIES_COUNT * 8)
        val levelMoves = table(L.PTR_LEVEL_MOVES)
        return List(L.SPECIES_COUNT) { id ->
            if (id % 50 == 0) progress.onProgress(ExtractionStep.POKEMON, id.toFloat() / L.SPECIES_COUNT)
            val s = id * 28
            val evs = stats.u16(s + 10)
            Species(
                id = id,
                name = names[id],
                types = listOf(stats.u8(s + 6), stats.u8(s + 7)).distinct(),
                baseStats = List(6) { stats.u8(s + it) },
                abilities = listOf(stats.u8(s + 22), stats.u8(s + 23)),
                catchRate = stats.u8(s + 8),
                baseExp = stats.u8(s + 9),
                evYield = List(6) { (evs shr (it * 2)) and 3 },
                heldItems = listOf(stats.u16(s + 12), stats.u16(s + 14)),
                genderRatio = stats.u8(s + 16),
                hatchCycles = stats.u8(s + 17),
                baseFriendship = stats.u8(s + 18),
                growthRate = stats.u8(s + 19),
                eggGroups = listOf(stats.u8(s + 20), stats.u8(s + 21)),
                machines = (0 until L.MACHINE_COUNT).filter { (compat.u8(id * 8 + it / 8) shr (it % 8)) and 1 == 1 },
                evolutions = (0 until 5).mapNotNull { i ->
                    val e = id * 40 + i * 8
                    if (evolutions.u16(e) == 0) null else Evolution(evolutions.u16(e), evolutions.u16(e + 2), evolutions.u16(e + 4))
                },
                levelMoves = readLevelMoves(rom.pointer(levelMoves + id * 4)),
            )
        }
    }

    private fun readLevelMoves(start: Int?): List<LevelMove> {
        if (start == null) return emptyList()
        val out = ArrayList<LevelMove>()
        var o = start
        while (out.size < 100) {
            val v = rom.u16(o)
            if (v == 0xFFFF) break
            out += LevelMove(v shr 9, v and 0x1FF)
            o += 2
        }
        return out
    }

    private fun readMoves(names: List<String>): List<Move> {
        val b = rom.read(table(L.PTR_MOVES), names.size * 12)
        return names.mapIndexed { i, name ->
            val o = i * 12
            Move(
                id = i,
                name = name,
                effect = b.u8(o),
                power = b.u8(o + 1),
                type = b.u8(o + 2),
                accuracy = b.u8(o + 3),
                pp = b.u8(o + 4),
                effectChance = b.u8(o + 5),
                priority = b.s8(o + 7),
                category = b.u8(o + 10), // ajouté par le hack : physique, spéciale ou statut par attaque
            )
        }
    }

    private fun readTypeChart(): TypeChart {
        val cells = MutableList(L.TYPE_COUNT * L.TYPE_COUNT) { 10 }
        var o = table(L.PTR_TYPE_CHART)
        var count = 0
        while (true) {
            val b = rom.read(o, 3)
            o += 3
            val attack = b.u8(0)
            if (attack == 0xFF) break
            if (attack == 0xFE) continue // séparateur : immunités levées par Clairvoyance
            check(attack < L.TYPE_COUNT && b.u8(1) < L.TYPE_COUNT && b.u8(2) in setOf(0, 5, 10, 20)) { "table des types illisible" }
            cells[attack * L.TYPE_COUNT + b.u8(1)] = b.u8(2)
            count++
        }
        check(count > 0) { "table des types vide" }
        return TypeChart(L.TYPE_COUNT, cells)
    }

    private fun readZones(locations: List<String>): List<Zone> {
        val groups = table(L.PTR_MAP_GROUPS)
        val byName = LinkedHashMap<String, MutableList<Pair<Int, List<Encounter>>>>()
        var header = table(L.PTR_WILD)
        while (true) {
            val h = rom.read(header, 20)
            header += 20
            if (h.u8(0) == 0xFF) break
            val encounters = WILD_TABLES.flatMapIndexed { i, slots -> readEncounters(rom.toOffset(h.u32(4 + i * 4)), slots) }
            if (encounters.isEmpty()) continue
            val map = rom.pointer(rom.pointer(groups + h.u8(0) * 4)!! + h.u8(1) * 4)!!
            val location = rom.u8(map + 0x14)
            byName.getOrPut(locations.getOrElse(location) { "Lieu $location" }) { ArrayList() } += location to encounters
        }
        return byName.map { (name, maps) ->
            val distinct = maps.distinctBy { it.second }
            val subs = distinct.mapIndexed { i, (_, list) -> SubZone(i, if (distinct.size > 1) "$name (${i + 1})" else name, list) }
            Zone(maps.first().first, name, subs)
        }.sortedBy { it.name }
    }

    /** Une table de rencontres : créneaux fusionnés par espèce et par méthode. */
    private fun readEncounters(info: Int?, slots: List<Pair<EncounterMethod, Int>>): List<Encounter> {
        if (info == null || rom.u8(info) == 0) return emptyList()
        val b = rom.read(rom.pointer(info + 4) ?: return emptyList(), slots.size * 4)
        return slots.mapIndexed { i, (method, rate) -> Encounter(b.u16(i * 4 + 2), b.u8(i * 4), b.u8(i * 4 + 1), method, rate) }
            .filter { it.species in 1 until L.SPECIES_COUNT }
            .groupBy { it.species to it.method }.values
            .map { g -> g[0].copy(minLevel = g.minOf { it.minLevel }, maxLevel = g.maxOf { it.maxLevel }, rate = g.sumOf { it.rate }) }
            .sortedWith(compareBy({ it.method.ordinal }, { -it.rate }))
    }

    private fun readTrainers(progress: ProgressListener): List<Trainer> {
        val b = rom.read(table(L.PTR_TRAINERS), L.TRAINER_COUNT * 40)
        val classTable = table(L.PTR_CLASS_NAMES)
        val classes = names(classTable, 107, 13)
        return (1 until L.TRAINER_COUNT).mapNotNull { id ->
            if (id % 100 == 0) progress.onProgress(ExtractionStep.TRAINERS, id.toFloat() / L.TRAINER_COUNT)
            val o = id * 40
            val name = Gen3Charset.decode(b, o + 4, 12)
            // Les dresseurs de Rouge Feu restés dans la ROM (nom vide ou tout en majuscules) ne servent plus.
            if (name != "???" && name.none { it.isLowerCase() }) return@mapNotNull null
            val count = b.u32(o + 32).toInt()
            val party = rom.toOffset(b.u32(o + 36))
            if (party == null || count !in 1..6) return@mapNotNull null
            val hasMoves = b.u8(o) and 1 != 0
            val hasItem = b.u8(o) and 2 != 0
            val size = if (hasMoves) 16 else 8
            val p = rom.read(party, count * size)
            Trainer(
                id = id,
                name = name,
                trainerClass = b.u8(o + 1),
                className = classes.getOrElse(b.u8(o + 1)) { "#${b.u8(o + 1)}" },
                double = b.u8(o + 24) != 0,
                items = List(4) { b.u16(o + 16 + it * 2) },
                pokemon = List(count) { i ->
                    val m = i * size
                    val moves = m + if (hasItem) 8 else 6
                    TrainerPokemon(
                        species = p.u16(m + 4),
                        form = 0,
                        level = p.u8(m + 2),
                        difficulty = p.u8(m),
                        item = if (hasItem) p.u16(m + 6) else 0,
                        moves = if (hasMoves) List(4) { p.u16(moves + it * 2) } else emptyList(),
                    )
                },
            )
        }
    }

    /** Icônes 32×32 en 4 bpp (première image de l'animation), 3 palettes partagées. */
    private fun readIcons(progress: ProgressListener): IconSheet {
        val icons = table(L.PTR_ICONS)
        val indices = rom.read(table(L.PTR_ICON_PALETTE_INDICES), L.SPECIES_COUNT)
        val paletteTable = table(L.PTR_ICON_PALETTES)
        val palettes = List(L.ICON_PALETTES) { p ->
            val b = rom.read(rom.pointer(paletteTable + p * 8)!!, 32)
            IntArray(16) { c -> if (c == 0) 0 else argb(b.u16(c * 2)) }
        }
        val width = ICON_COLUMNS * ICON_CELL
        val height = (L.SPECIES_COUNT + ICON_COLUMNS - 1) / ICON_COLUMNS * ICON_CELL
        val sheet = IntArray(width * height)
        for (s in 0 until L.SPECIES_COUNT) {
            if (s % 50 == 0) progress.onProgress(ExtractionStep.ICONS, s.toFloat() / L.SPECIES_COUNT)
            val b = rom.read(rom.pointer(icons + s * 4) ?: continue, 512)
            val palette = palettes.getOrElse(indices.u8(s)) { palettes[0] }
            val origin = s / ICON_COLUMNS * ICON_CELL * width + s % ICON_COLUMNS * ICON_CELL
            for (i in 0 until 1024) {
                // i-ème pixel dans l'ordre des tuiles 8×8, 4 tuiles par ligne
                val tile = i / 64
                val x = tile % 4 * 8 + i % 8
                val y = tile / 4 * 8 + i % 64 / 8
                sheet[origin + y * width + x] = palette[(b.u8(i / 2) shr (i % 2 * 4)) and 0xF]
            }
        }
        return IconSheet(width, height, ICON_CELL, ICON_COLUMNS, sheet)
    }

    private fun argb(bgr555: Int): Int {
        fun channel(shift: Int) = ((bgr555 shr shift) and 31) * 255 / 31
        return (0xFF shl 24) or (channel(0) shl 16) or (channel(5) shl 8) or channel(10)
    }

    private companion object {
        const val ICON_CELL = 32
        const val ICON_COLUMNS = 32

        /** Les 4 tables d'une carte (herbes, eau, éclate-roc, pêche) : méthode et taux de chaque créneau. */
        val WILD_TABLES: List<List<Pair<EncounterMethod, Int>>> = listOf(
            listOf(20, 20, 10, 10, 10, 10, 5, 5, 4, 4, 1, 1).map { EncounterMethod.GRASS to it },
            listOf(60, 30, 5, 4, 1).map { EncounterMethod.SURF to it },
            listOf(60, 30, 5, 4, 1).map { EncounterMethod.ROCK_SMASH to it },
            listOf(70, 30).map { EncounterMethod.OLD_ROD to it } +
                listOf(60, 20, 20).map { EncounterMethod.GOOD_ROD to it } +
                listOf(40, 40, 15, 4, 1).map { EncounterMethod.SUPER_ROD to it },
        )
    }
}
