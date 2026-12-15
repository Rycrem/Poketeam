package io.github.rycrem.poketeam.games.platinum

/**
 * Description du format Platine US (chemins, index de textes, offsets ARM9 par défaut).
 * Ce ne sont pas des données de jeu : les offsets ARM9 servent de valeur par défaut et
 * sont vérifiés/retrouvés par signature.
 */
object PlatinumLayout {
    const val MSG = "msgdata/pl_msg.narc"
    const val PERSONAL = "poketool/personal/pl_personal.narc"
    const val EVO = "poketool/personal/evo.narc"
    const val LEVEL_MOVES = "poketool/personal/wotbl.narc"
    const val MOVES = "poketool/waza/pl_waza_tbl.narc"
    const val ENCOUNTERS = "fielddata/encountdata/pl_enc_data.narc"
    const val TRAINER_DATA = "poketool/trainer/trdata.narc"
    const val TRAINER_POKE = "poketool/trainer/trpoke.narc"
    const val ICONS = "poketool/icongra/pl_poke_icon.narc"

    // Index des fichiers de texte (Platine US)
    const val TEXT_SPECIES = 412
    const val TEXT_MOVES = 647
    const val TEXT_ABILITIES = 610
    const val TEXT_ABILITY_DESC = 612
    const val TEXT_ITEMS = 392
    const val TEXT_LOCATIONS = 433
    const val TEXT_TYPES = 624
    const val TEXT_NATURES = 202
    const val TEXT_TRAINER_NAMES = 618
    const val TEXT_TRAINER_CLASSES = 619

    const val PERSONAL_SIZE = 44
    const val SPECIES_COUNT = 494 // 0..493
    const val MACHINE_COUNT = 100
    const val TM_COUNT = 92

    // Offsets ARM9 connus (Renegade Platinum), vérifiés par signature
    const val ARM9_TM_TABLE = 0xF0BFC
    const val ARM9_ICON_PALETTES = 0xF0780
    const val ARM9_MAP_HEADERS = 0xE601C
    const val MAP_HEADER_SIZE = 24
    const val MAP_HEADER_COUNT = 593

    /** Les 8 CS (Coupe, Vol, Surf, Force, Anti-Brume, Éclate-Roc, Cascade, Escalade). */
    val HM_SIGNATURE = intArrayOf(15, 19, 57, 70, 432, 249, 127, 431)
    val ICON_PALETTE_SIGNATURE = byteArrayOf(1, 1, 1, 0, 0, 0, 0, 2, 2)

    /** Entrées de pl_personal.narc 494–505 : formes alternatives (espèce → [(entrée, nom)]). */
    val FORMS: Map<Int, List<Pair<Int, String>>> = mapOf(
        386 to listOf(494 to "Attack", 495 to "Defense", 496 to "Speed"),
        413 to listOf(497 to "Sandy", 498 to "Trash"),
        487 to listOf(499 to "Origin"),
        492 to listOf(500 to "Sky"),
        479 to listOf(501 to "Heat", 502 to "Wash", 503 to "Frost", 504 to "Fan", 505 to "Mow"),
    )

    // Save (512 Ko)
    const val SAVE_SIZE = 0x80000
    const val COPY_OFFSET = 0x40000
    const val GENERAL_SIZE = 0xCF2C
    const val STORAGE_OFFSET = 0xCF2C
    const val STORAGE_SIZE = 0x121E4
    const val FOOTER_SIZE = 0x14
    const val COUNTER_FROM_END = 0x10

    const val G_NAME = 0x68
    const val G_TID = 0x78
    const val G_SID = 0x7A
    const val G_MONEY = 0x7C
    const val G_GENDER = 0x80
    const val G_BADGES = 0x82
    const val G_HOURS = 0x8A
    const val G_MINUTES = 0x8C
    const val G_SECONDS = 0x8D
    const val G_PARTY_COUNT = 0x9C
    const val G_PARTY = 0xA0
    const val G_DEX_MAGIC = 0x1328
    const val G_DEX_CAUGHT = 0x132C
    const val G_DEX_SEEN = 0x136C
    const val DEX_BYTES = 64
    const val DEX_MAGIC = 0xBEEFCAFEL

    const val BOX_COUNT = 18
    const val BOX_SIZE = 30
    const val MAX_MONEY = 999_999L
}
