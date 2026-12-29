package io.github.rycrem.poketeam.games.odyssey

/**
 * Pokémon Odyssey est bâti sur Rouge Feu US v1.0 (code BPRE). Les tables ont été déplacées par le hack :
 * on ne garde ici que l'emplacement des pointeurs du code qui y mènent, jamais l'adresse des tables.
 */
object OdysseyLayout {
    const val SPECIES_COUNT = 412
    const val ITEM_COUNT = 375
    const val TRAINER_COUNT = 743
    const val TYPE_COUNT = 18
    const val MAX_MOVES = 512
    const val MAX_ABILITIES = 256
    const val TM_COUNT = 50
    const val MACHINE_COUNT = 58
    const val ICON_PALETTES = 3

    // Pointeurs de l'en-tête de Rouge Feu
    const val PTR_ICONS = 0x138
    const val PTR_ICON_PALETTE_INDICES = 0x13C
    const val PTR_ICON_PALETTES = 0x140
    const val PTR_SPECIES_NAMES = 0x144
    const val PTR_MOVE_NAMES = 0x148
    const val PTR_BASE_STATS = 0x1BC
    const val PTR_ABILITY_NAMES = 0x1C0
    const val PTR_ABILITY_DESCRIPTIONS = 0x1C4
    const val PTR_ITEMS = 0x1C8
    const val PTR_MOVES = 0x1CC

    // Pointeurs présents dans le code
    const val PTR_TRAINERS = 0xFC00
    const val PTR_TYPE_CHART = 0x1E944
    const val PTR_TYPE_NAMES = 0x309C8
    const val PTR_LEVEL_MOVES = 0x3EA7C
    const val PTR_EVOLUTIONS = 0x42F6C
    const val PTR_DEX_NUMBERS = 0x4323C
    const val PTR_MACHINE_COMPAT = 0x43C68
    const val PTR_NATURE_NAMES = 0x488B8
    const val PTR_MAP_GROUPS = 0x5524C
    const val PTR_WILD = 0x82990
    const val PTR_LOCATION_NAMES = 0xC0C94
    const val PTR_CLASS_NAMES = 0xD80A0
    const val PTR_MACHINES = 0x125A8C

    /** Les noms de lieux commencent au lieu 0x58 (les précédents sont ceux de Rubis et Saphir). */
    const val FIRST_LOCATION = 0x58
    const val LOCATION_COUNT = 109

    // Save (128 Ko) : deux copies de 14 secteurs de 4 Ko, dans un ordre qui tourne à chaque sauvegarde
    const val SAVE_SIZE = 0x20000
    const val SECTOR_SIZE = 0x1000
    const val SECTOR_COUNT = 14
    const val SECTOR_ID = 0xFF4
    const val SECTOR_CHECKSUM = 0xFF6
    const val SECTOR_SIGNATURE = 0xFF8
    const val SECTOR_COUNTER = 0xFFC
    const val SIGNATURE = 0x08012025L
    const val SECTOR_DATA = 0xFF0

    /** Octets couverts par le checksum de chaque secteur. */
    val SECTOR_SIZES: List<Int> = listOf(0xF24, 0xFF0, 0xFF0, 0xFF0, 0xD98) + List(8) { 0xFF0 } + 0x450

    // Bloc 2 (secteur 0)
    const val NAME = 0x00
    const val GENDER = 0x08
    const val TID = 0x0A
    const val SID = 0x0C
    const val HOURS = 0x0E
    const val MINUTES = 0x10
    const val SECONDS = 0x11
    const val DEX_CAUGHT = 0x28
    const val DEX_SEEN = 0x5C
    const val DEX_BYTES = 52
    const val SECURITY_KEY = 0xF20

    // Bloc 1 (secteurs 1 à 4)
    const val PARTY_COUNT = 0x34
    const val PARTY = 0x38
    const val MONEY = 0x290
    const val DEX_SEEN_COPY_1 = 0x5F8
    const val DEX_SEEN_COPY_2 = 0x3A18
    const val BADGES = 0xFE4

    // Boîtes (secteurs 5 à 13)
    const val BOXES = 4
    const val BOX_COUNT = 14
    const val BOX_SIZE = 30
    const val MAX_MONEY = 999_999L
}
