package io.github.rycrem.poketeam.games.platinum

import io.github.rycrem.poketeam.core.analysis.TypeChartFallback
import io.github.rycrem.poketeam.core.game.ExtractionResult
import io.github.rycrem.poketeam.core.game.ExtractionStep
import io.github.rycrem.poketeam.core.game.IconSheet
import io.github.rycrem.poketeam.core.game.ProgressListener
import io.github.rycrem.poketeam.core.io.indexOf
import io.github.rycrem.poketeam.core.io.s8
import io.github.rycrem.poketeam.core.io.u16
import io.github.rycrem.poketeam.core.io.u16Pattern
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
import io.github.rycrem.poketeam.core.nds.Narc
import io.github.rycrem.poketeam.core.nds.NdsRom
import io.github.rycrem.poketeam.core.text.Gen4Text
import io.github.rycrem.poketeam.games.platinum.PlatinumLayout as L

/** Extraction complète des données d'une ROM Platine (ou dérivée) vers le modèle commun. */
class PlatinumRomExtractor(private val rom: NdsRom, private val profileId: String, private val gameName: String) {
    private val warnings = ArrayList<String>()
    private val msg: Narc by lazy { rom.narc(L.MSG) }
    private val textCache = HashMap<Int, List<String>>()

    fun text(index: Int): List<String> = textCache.getOrPut(index) {
        runCatching { Gen4Text.decode(msg.file(index)) }.getOrElse {
            warnings += "Texte $index illisible : ${it.message}"
            emptyList()
        }
    }

    fun extract(progress: ProgressListener): ExtractionResult {
        progress.onProgress(ExtractionStep.TEXTS, 0f)
        val speciesNames = text(L.TEXT_SPECIES)
        val moveNames = text(L.TEXT_MOVES)
        val abilityNames = text(L.TEXT_ABILITIES)
        val abilityDesc = text(L.TEXT_ABILITY_DESC)
        val items = text(L.TEXT_ITEMS)
        val locations = text(L.TEXT_LOCATIONS)
        val types = text(L.TEXT_TYPES).take(32)
        val natures = text(L.TEXT_NATURES).take(25)
        progress.onProgress(ExtractionStep.TEXTS, 1f)
        if (speciesNames.size < L.SPECIES_COUNT) warnings += "Liste des noms de Pokémon incomplète (${speciesNames.size})."
        if (types.size < 17) warnings += "Liste des types inattendue (${types.size})."

        val arm9 = rom.arm9
        val machines = findMachines(arm9)

        progress.onProgress(ExtractionStep.POKEMON, 0f)
        val (species, forms) = readSpecies(speciesNames, progress)

        progress.onProgress(ExtractionStep.MOVES, 0f)
        val moves = readMoves(moveNames)
        progress.onProgress(ExtractionStep.MOVES, 1f)
        val abilities = abilityNames.mapIndexed { i, n -> Ability(i, n, abilityDesc.getOrElse(i) { "" }) }

        progress.onProgress(ExtractionStep.ZONES, 0f)
        val zones = runCatching { readZones(arm9, locations) }.getOrElse {
            warnings += "Zones de capture non extraites : ${it.message}"
            emptyList()
        }
        progress.onProgress(ExtractionStep.ZONES, 1f)

        progress.onProgress(ExtractionStep.TRAINERS, 0f)
        val trainers = runCatching { readTrainers(progress) }.getOrElse {
            warnings += "Dresseurs non extraits : ${it.message}"
            emptyList()
        }
        val leaders = gymLeaders(trainers)
        progress.onProgress(ExtractionStep.TRAINERS, 1f)

        progress.onProgress(ExtractionStep.TYPES, 0f)
        val romChart = runCatching { TypeChartScanner.find(rom, types.size) }.getOrNull()
        val chart: TypeChart = romChart ?: TypeChartFallback.build(types).also {
            warnings += "Table des types introuvable dans la ROM : table de la 6e génération utilisée à la place."
        }
        val typeNames = if (chart.size > types.size) TypeChartFallback.NAMES.take(chart.size) else types.take(chart.size)
        progress.onProgress(ExtractionStep.TYPES, 1f)

        progress.onProgress(ExtractionStep.ICONS, 0f)
        val icons = runCatching { PlatinumIcons.extract(rom, arm9, L.SPECIES_COUNT) { progress.onProgress(ExtractionStep.ICONS, it) } }
            .getOrElse { warnings += "Icônes non extraites : ${it.message}"; null }
        progress.onProgress(ExtractionStep.ICONS, 1f)

        val data = GameData(
            profileId = profileId,
            gameName = gameName,
            gameCode = rom.gameCode,
            types = typeNames,
            typeChart = chart,
            typeChartFromRom = romChart != null,
            species = species,
            forms = forms,
            moves = moves,
            abilities = abilities,
            items = items,
            natures = natures,
            machines = machines,
            machineCountTm = L.TM_COUNT,
            locations = locations,
            zones = zones,
            trainers = trainers,
            gymLeaders = leaders,
            hasIcons = icons != null,
            iconColumns = icons?.columns ?: 32,
            iconSize = icons?.cell ?: 32,
            warnings = warnings.toList(),
        )
        return ExtractionResult(data, icons)
    }

    // --- Machines (CT/CS) ---------------------------------------------------------------

    fun findMachines(arm9: ByteArray): List<Int> {
        val sig = u16Pattern(*L.HM_SIGNATURE)
        val hmOffset = L.TM_COUNT * 2
        val default = L.ARM9_TM_TABLE
        val start = if (default + 200 <= arm9.size && matchesAt(arm9, default + hmOffset, sig)) default else {
            val found = arm9.indexOf(sig, 0, 2)
            if (found < hmOffset) {
                warnings += "Table des CT/CS introuvable dans l'ARM9."
                return emptyList()
            }
            found - hmOffset
        }
        return (0 until L.MACHINE_COUNT).map { arm9.u16(start + it * 2) }
    }

    private fun matchesAt(b: ByteArray, o: Int, p: ByteArray): Boolean {
        if (o < 0 || o + p.size > b.size) return false
        for (i in p.indices) if (b[o + i] != p[i]) return false
        return true
    }

    // --- Pokémon -------------------------------------------------------------------------

    private fun readSpecies(names: List<String>, progress: ProgressListener): Pair<List<Species>, List<Species>> {
        val personal = rom.narc(L.PERSONAL)
        val evo = runCatching { rom.narc(L.EVO) }.getOrNull()
        val learn = runCatching { rom.narc(L.LEVEL_MOVES) }.getOrNull()
        fun build(entry: Int, id: Int, name: String, baseSpecies: Int, form: Int, formName: String?): Species {
            val p = personal.file(entry)
            val machines = (0 until L.MACHINE_COUNT).filter { i ->
                val byte = 0x1C + i / 8
                byte < p.size && (p.u8(byte) shr (i % 8)) and 1 == 1
            }
            val evs = p.u16(10)
            return Species(
                id = id,
                name = name,
                types = listOf(p.u8(6), p.u8(7)).distinct(),
                baseStats = (0 until 6).map { p.u8(it) },
                abilities = listOf(p.u8(22), p.u8(23)),
                catchRate = p.u8(8),
                baseExp = p.u8(9),
                evYield = (0 until 6).map { (evs shr (it * 2)) and 3 },
                heldItems = listOf(p.u16(12), p.u16(14)),
                genderRatio = p.u8(16),
                hatchCycles = p.u8(17),
                baseFriendship = p.u8(18),
                growthRate = p.u8(19),
                eggGroups = listOf(p.u8(20), p.u8(21)),
                machines = machines,
                evolutions = evo?.takeIf { entry < it.count }?.let { readEvolutions(it.file(entry)) } ?: emptyList(),
                levelMoves = learn?.takeIf { entry < it.count }?.let { readLevelMoves(it.file(entry)) } ?: emptyList(),
                baseSpecies = baseSpecies,
                form = form,
                formName = formName,
            )
        }
        val count = minOf(L.SPECIES_COUNT, personal.count)
        val forms = ArrayList<Species>()
        val formIndex = HashMap<Int, List<Int>>()
        L.FORMS.forEach { (base, list) ->
            val idx = ArrayList<Int>()
            list.forEachIndexed { f, (entry, label) ->
                if (entry < personal.count) {
                    idx += forms.size
                    forms += build(entry, base, names.getOrElse(base) { "#$base" }, base, f + 1, label)
                }
            }
            formIndex[base] = idx
        }
        val species = (0 until count).map { id ->
            if (id % 50 == 0) progress.onProgress(io.github.rycrem.poketeam.core.game.ExtractionStep.POKEMON, id.toFloat() / count)
            build(id, id, names.getOrElse(id) { "#$id" }, id, 0, null).copy(forms = formIndex[id] ?: emptyList())
        }
        progress.onProgress(io.github.rycrem.poketeam.core.game.ExtractionStep.POKEMON, 1f)
        return species to forms
    }

    private fun readEvolutions(b: ByteArray): List<Evolution> = (0 until 7).mapNotNull { i ->
        val o = i * 6
        if (o + 6 > b.size) return@mapNotNull null
        val method = b.u16(o)
        if (method == 0) null else Evolution(method, b.u16(o + 2), b.u16(o + 4))
    }

    private fun readLevelMoves(b: ByteArray): List<LevelMove> {
        val out = ArrayList<LevelMove>()
        var o = 0
        while (o + 1 < b.size) {
            val v = b.u16(o)
            if (v == 0xFFFF) break
            out += LevelMove(v shr 9, v and 0x1FF)
            o += 2
        }
        return out
    }

    private fun readMoves(names: List<String>): List<Move> {
        val narc = rom.narc(L.MOVES)
        return (0 until narc.count).map { i ->
            val b = narc.file(i)
            Move(
                id = i,
                name = names.getOrElse(i) { "#$i" },
                effect = b.u16(0),
                category = b.u8(2),
                power = b.u8(3),
                type = b.u8(4),
                accuracy = b.u8(5),
                pp = b.u8(6),
                effectChance = b.u8(7),
                priority = b.s8(10),
            )
        }
    }

    // --- Zones ---------------------------------------------------------------------------

    private data class MapHeader(val encounterId: Int, val location: Int)

    fun findMapHeaders(arm9: ByteArray, encounterCount: Int, locationCount: Int): Int {
        fun valid(o: Int): Boolean {
            if (o + L.MAP_HEADER_SIZE > arm9.size) return false
            val music = arm9.u16(o + 10)
            val enc = arm9.u16(o + 14)
            val loc = arm9.u8(o + 18)
            return music in 1000..1300 && (enc == 0xFFFF || enc < encounterCount) && loc < locationCount
        }
        fun run(o: Int, need: Int): Boolean {
            for (i in 0 until need) if (!valid(o + i * L.MAP_HEADER_SIZE)) return false
            return true
        }
        if (run(L.ARM9_MAP_HEADERS, 400)) return L.ARM9_MAP_HEADERS
        var o = 0
        while (o + 400 * L.MAP_HEADER_SIZE <= arm9.size) {
            if (valid(o) && run(o, 401)) return o
            o += 4
        }
        throw IllegalStateException("en-têtes de cartes introuvables dans l'ARM9")
    }

    private fun readZones(arm9: ByteArray, locations: List<String>): List<Zone> {
        val enc = rom.narc(L.ENCOUNTERS)
        val start = findMapHeaders(arm9, enc.count, locations.size.coerceAtLeast(1))
        val headers = ArrayList<MapHeader>()
        var o = start
        while (o + L.MAP_HEADER_SIZE <= arm9.size && headers.size < 2048) {
            val music = arm9.u16(o + 10)
            if (music !in 1000..1300) break
            headers += MapHeader(arm9.u16(o + 14), arm9.u8(o + 18))
            o += L.MAP_HEADER_SIZE
        }
        val byLocation = LinkedHashMap<Int, LinkedHashSet<Int>>()
        headers.forEach { h ->
            if (h.encounterId != 0xFFFF && h.encounterId < enc.count) byLocation.getOrPut(h.location) { LinkedHashSet() }.add(h.encounterId)
        }
        val cache = HashMap<Int, List<Encounter>>()
        return byLocation.map { (loc, ids) ->
            val name = locations.getOrElse(loc) { "Lieu $loc" }
            val subs = ids.mapIndexed { i, id ->
                val list = cache.getOrPut(id) { EncounterParser.parse(enc.file(id)) }
                SubZone(id, if (ids.size > 1) "$name (${i + 1})" else name, list)
            }.filter { it.encounters.isNotEmpty() }
            Zone(loc, name, subs)
        }.filter { it.subZones.isNotEmpty() }.sortedBy { it.name }
    }

    // --- Dresseurs -----------------------------------------------------------------------

    private fun readTrainers(progress: ProgressListener): List<Trainer> {
        val data = rom.narc(L.TRAINER_DATA)
        val pokes = rom.narc(L.TRAINER_POKE)
        val names = text(L.TEXT_TRAINER_NAMES)
        val classes = text(L.TEXT_TRAINER_CLASSES)
        val n = minOf(data.count, pokes.count)
        return (0 until n).mapNotNull { id ->
            if (id % 100 == 0) progress.onProgress(ExtractionStep.TRAINERS, id.toFloat() / n)
            val d = data.file(id)
            if (d.size < 20) return@mapNotNull null
            val flags = d.u8(0)
            val cls = d.u8(1)
            val count = d.u8(3)
            val hasMoves = flags and 1 != 0
            val hasItem = flags and 2 != 0
            val size = 6 + (if (hasItem) 2 else 0) + (if (hasMoves) 8 else 0) + 2
            val pb = pokes.file(id)
            val mons = (0 until count).mapNotNull { i ->
                val o = i * size
                if (o + size > pb.size) return@mapNotNull null
                var p = o + 6
                val item = if (hasItem) pb.u16(p).also { p += 2 } else 0
                val moves = if (hasMoves) (0 until 4).map { pb.u16(p + it * 2) }.also { p += 8 } else emptyList()
                val sp = pb.u16(o + 4)
                TrainerPokemon(
                    species = sp and 0x3FF,
                    form = sp shr 10,
                    level = pb.u16(o + 2),
                    difficulty = pb.u8(o),
                    item = item,
                    moves = moves,
                )
            }
            Trainer(
                id = id,
                name = names.getOrElse(id) { "#$id" },
                trainerClass = cls,
                className = classes.getOrElse(cls) { "#$cls" },
                double = d.u32(16) != 0L,
                items = (0 until 4).map { d.u16(4 + it * 2) },
                pokemon = mons,
            )
        }
    }

    /** Champions : classe « Leader », premier combat de chaque champion (on ignore les revanches 81+). */
    private fun gymLeaders(trainers: List<Trainer>): List<Int> {
        val leaders = trainers.filter { it.className.trim().equals("Leader", ignoreCase = true) && it.pokemon.isNotEmpty() }
        return leaders.groupBy { it.name }.values.map { group ->
            group.filter { it.maxLevel < 81 }.ifEmpty { group }.minWith(compareBy({ it.maxLevel }, { it.id }))
        }.sortedWith(compareBy({ it.maxLevel }, { it.id })).map { it.id }
    }
}

/** Fichier de rencontres de pl_enc_data.narc (424 octets). */
object EncounterParser {
    private val GRASS_RATES = intArrayOf(20, 20, 10, 10, 10, 10, 5, 5, 4, 4, 1, 1)
    private val SURF_RATES = intArrayOf(60, 30, 5, 4, 1)
    private val ROD_RATES = intArrayOf(40, 40, 15, 4, 1)

    fun parse(b: ByteArray): List<Encounter> {
        if (b.size < 0x1A8) return emptyList()
        val out = ArrayList<Encounter>()
        val grassRate = b.u32(0)
        if (grassRate > 0) {
            val levels = IntArray(12) { b.u32(4 + it * 8).toInt() and 0xFF }
            val species = IntArray(12) { b.u32(8 + it * 8).toInt() and 0x7FF }
            for (i in 0 until 12) if (species[i] != 0) out += Encounter(species[i], levels[i], levels[i], EncounterMethod.GRASS, GRASS_RATES[i])
            fun replace(off: Int, slots: IntArray, method: EncounterMethod) {
                slots.forEachIndexed { k, slot ->
                    val sp = b.u32(off + k * 4).toInt() and 0x7FF
                    if (sp != 0 && sp != species[slot]) out += Encounter(sp, levels[slot], levels[slot], method, GRASS_RATES[slot])
                }
            }
            replace(0x64, intArrayOf(0, 1), EncounterMethod.SWARM)
            replace(0x6C, intArrayOf(2, 3), EncounterMethod.DAY)
            replace(0x74, intArrayOf(2, 3), EncounterMethod.NIGHT)
            replace(0x7C, intArrayOf(4, 5, 10, 11), EncounterMethod.RADAR)
            replace(0xA4, intArrayOf(8, 9), EncounterMethod.GBA_RUBY)
            replace(0xAC, intArrayOf(8, 9), EncounterMethod.GBA_SAPPHIRE)
            replace(0xB4, intArrayOf(8, 9), EncounterMethod.GBA_EMERALD)
            replace(0xBC, intArrayOf(8, 9), EncounterMethod.GBA_FIRERED)
            replace(0xC4, intArrayOf(8, 9), EncounterMethod.GBA_LEAFGREEN)
        }
        fun water(off: Int, method: EncounterMethod, rates: IntArray) {
            if (b.u32(off) == 0L) return
            for (i in 0 until 5) {
                val o = off + 4 + i * 8
                val max = b.u8(o); val min = b.u8(o + 1)
                val sp = b.u32(o + 4).toInt() and 0x7FF
                if (sp != 0) out += Encounter(sp, minOf(min, max), maxOf(min, max), method, rates[i])
            }
        }
        water(0xCC, EncounterMethod.SURF, SURF_RATES)
        water(0x124, EncounterMethod.OLD_ROD, SURF_RATES)
        water(0x150, EncounterMethod.GOOD_ROD, ROD_RATES)
        water(0x17C, EncounterMethod.SUPER_ROD, ROD_RATES)
        return merge(out)
    }

    /** Fusionne les créneaux identiques (même espèce, même méthode) : taux additionnés, niveaux min/max. */
    fun merge(list: List<Encounter>): List<Encounter> =
        list.groupBy { it.species to it.method }.map { (_, g) ->
            Encounter(g[0].species, g.minOf { it.minLevel }, g.maxOf { it.maxLevel }, g[0].method, g.sumOf { it.rate })
        }.sortedWith(compareBy({ it.method.ordinal }, { -it.rate }))
}
