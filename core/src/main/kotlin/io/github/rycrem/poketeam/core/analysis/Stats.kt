package io.github.rycrem.poketeam.core.analysis

/** Formules du moteur gen 4 (indépendantes des données du jeu). */
object Stats {
    val STAT_NAMES = listOf("PV", "Atq", "Déf", "Vit", "AtqSpé", "DéfSpé")

    /** Stat augmentée par la nature (index 1..5 dans l'ordre PV, Atq, Déf, Vit, AtqSpé, DéfSpé), ou -1. */
    fun natureUp(nature: Int): Int = if (nature / 5 == nature % 5) -1 else NATURE_ORDER[nature / 5]
    fun natureDown(nature: Int): Int = if (nature / 5 == nature % 5) -1 else NATURE_ORDER[nature % 5]

    /** L'ordre interne des natures est Atq, Déf, Vit, AtqSpé, DéfSpé. */
    private val NATURE_ORDER = intArrayOf(1, 2, 3, 4, 5)

    /** Nature dont le bonus/malus correspond (−1 = neutre). */
    fun natureFor(up: Int, down: Int): Int {
        for (n in 0 until 25) if (natureUp(n) == up && natureDown(n) == down) return n
        return 0
    }

    fun natureMultiplier(nature: Int, stat: Int): Int = when (stat) {
        natureUp(nature) -> 110
        natureDown(nature) -> 90
        else -> 100
    }

    fun stat(stat: Int, base: Int, iv: Int, ev: Int, level: Int, nature: Int, shedinja: Boolean = false): Int {
        val core = (2 * base + iv + ev / 4) * level / 100
        return if (stat == 0) {
            if (shedinja) 1 else core + level + 10
        } else {
            (core + 5) * natureMultiplier(nature, stat) / 100
        }
    }

    fun allStats(base: List<Int>, ivs: List<Int>, evs: List<Int>, level: Int, nature: Int, shedinja: Boolean = false): List<Int> =
        (0 until 6).map { stat(it, base[it], ivs[it], evs[it], level, nature, shedinja) }

    /** Expérience totale nécessaire pour atteindre [level] selon la courbe de croissance. */
    fun expForLevel(growth: Int, level: Int): Long {
        if (level <= 1) return 0
        val n = level.toLong()
        val n3 = n * n * n
        val v = when (growth) {
            0 -> n3
            1 -> when {
                n <= 50 -> n3 * (100 - n) / 50
                n <= 68 -> n3 * (150 - n) / 100
                n <= 98 -> n3 * ((1911 - 10 * n) / 3) / 500
                else -> n3 * (160 - n) / 100
            }
            2 -> when {
                n <= 15 -> n3 * ((n + 1) / 3 + 24) / 50
                n <= 36 -> n3 * (n + 14) / 50
                else -> n3 * (n / 2 + 32) / 50
            }
            3 -> 6 * n3 / 5 - 15 * n * n + 100 * n - 140
            4 -> 4 * n3 / 5
            5 -> 5 * n3 / 4
            else -> n3
        }
        return v.coerceAtLeast(0)
    }

    fun levelForExp(growth: Int, exp: Long): Int {
        var lvl = 1
        while (lvl < 100 && expForLevel(growth, lvl + 1) <= exp) lvl++
        return lvl
    }

    /** Type de Puissance Cachée : index dans la liste des 16 types « standards » (Combat…Ténèbres). */
    fun hiddenPowerIndex(ivs: List<Int>): Int {
        val order = intArrayOf(0, 1, 2, 3, 4, 5) // PV, Atq, Déf, Vit, AtqSpé, DéfSpé
        var sum = 0
        order.forEachIndexed { bit, stat -> sum += (ivs[stat] and 1) shl bit }
        return sum * 15 / 63
    }

    fun hiddenPowerPower(ivs: List<Int>): Int {
        var sum = 0
        for (bit in 0 until 6) sum += ((ivs[bit] shr 1) and 1) shl bit
        return sum * 40 / 63 + 30
    }

    /** Noms anglais des types de Puissance Cachée, dans l'ordre de la formule. */
    val HIDDEN_POWER_TYPES = listOf(
        "FIGHTING", "FLYING", "POISON", "GROUND", "ROCK", "BUG", "GHOST", "STEEL",
        "FIRE", "WATER", "GRASS", "ELECTRIC", "PSYCHIC", "ICE", "DRAGON", "DARK",
    )

    fun genderOf(pid: Long, genderRatio: Int): Int = when (genderRatio) {
        255 -> 2
        254 -> 1
        0 -> 0
        else -> if ((pid and 0xFF).toInt() < genderRatio) 1 else 0
    }
}
