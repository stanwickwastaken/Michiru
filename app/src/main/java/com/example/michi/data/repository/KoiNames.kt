// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

/**
 * Random usernames given on first launch, all about koi, fish and their ponds. Either a name of its own
 * (a koi variety, a Japanese pond word, an English fish-like name), or a two-part name: a describing word and a
 * fish word, such as "MoonlitKoi" or "JadeRipple". At most 12 letters, so it fits under the profile picture.
 */
object KoiNames {
    /** Names on their own. */
    private val single = listOf(
        // Koi varieties
        "Kohaku", "Sanke", "Showa", "Asagi", "Shusui", "Ogon", "Tancho", "Bekko", "Utsuri", "Goshiki", "Kujaku",
        "Ochiba", "Chagoi", "Soragoi", "Benigoi", "Kumonryu", "Hariwake", "Kikokuryu", "Yamabuki", "Matsuba",
        "Karashi", "Midorigoi", "Kinginrin", "Ginrin", "Hikari", "Kigoi", "Goromo", "Sumi", "Beni",
        // Japanese words of the pond
        "Nishiki", "Nishikigoi", "Hamon", "Minamo", "Suiren", "Hasu", "Mizuumi", "Koinobori", "Ryumon",
        "Kingyo", "Medaka", "Ayu", "Funa", "Sazanami", "Mizutama", "Awa", "Shizuku", "Seseragi", "Uroko",
        "Hirehire", "Taki", "Kawase", "Komorebi", "Yugure", "Tsukiyo", "Hotaru", "Akatombo", "Shinsui",
        // English names
        "Ripplefin", "Goldscale", "Lotusfin", "Moonscale", "Pondlight", "Finnegan", "Finley",
        "Bubbles", "Splashy", "Scalesworth", "Gillbert", "Carpenter", "Koifection", "Koincidence", "Koidream", "Pondling", "Minnowmoon", "Driftfin", "Glimmerfin",
        "Silverfin", "Emberfin", "Velvetfin", "Willowfin", "Mistfin", "Dawnfin", "Duskfin", "Starfin", "Rainfin",
        "Snowfin", "Coralfin", "Amberscale", "Pearlscale", "Jadescale", "Rubyscale", "Lilypond", "Reedswim",
        "Pebblefish", "Lanternfish", "Moonfish", "Sunfish", "Starfish", "Rainbowfish", "Angelfish", "Goldfish",
        "Pondkeeper", "Waterlily", "Wavelet", "Brooklet", "Streamlet", "Wellspring", "Stillwater",
    )

    /** First part of a two-part name. */
    private val first = listOf(
        "Golden", "Silver", "Crimson", "Scarlet", "Amber", "Ivory", "Jade", "Coral", "Pearl", "Ember", "Ruby",
        "Copper", "Bronze", "Plum", "Cherry", "Sakura", "Azure", "Indigo", "Velvet", "Silken", "Misty", "Moonlit",
        "Sunlit", "Starry", "Rainy", "Snowy", "Frosty", "Dewy", "Mossy", "Lotus", "Willow", "Lily", "Bamboo",
        "Lantern", "Paper", "Dawn", "Dusk", "Autumn", "Spring", "Summer", "Winter", "Midnight", "Quiet", "Gentle",
        "Calm", "Still", "Swift", "Lucky", "Little", "Tiny", "Brave", "Sleepy", "Dreamy", "Shy", "Wise", "Happy",
        "Lazy", "Spotted", "Painted", "Speckled", "Drifting", "Gliding", "Wandering", "Dancing", "Glowing",
        "Shining", "Bubbly", "Mellow", "Cozy", "Fuzzy", "Noble", "Royal", "Mystic", "Hidden", "Secret", "Wild",
    )

    /** Second part of a two-part name. */
    private val second = listOf(
        "Koi", "Fin", "Ripple", "Splash", "Bubble", "Tail", "Wave", "Drift", "Carp", "Minnow", "Glider", "Dancer",
        "Dreamer", "Whisker", "Scale", "Pond", "Stream", "Swimmer", "Guppy", "Fry", "Current", "Shimmer", "Gleam",
        "Pebble", "Lagoon",
    )

    private const val MAX_LENGTH = 12

    /** Every possible name (a few thousand). */
    val all: List<String> by lazy {
        val pairs = first.flatMap { a -> second.map { b -> a + b } }
            // "LotusLotus"-like repeats and names too long for the profile card are left out.
            .filter { it.length <= MAX_LENGTH }
            .filterNot { name -> first.any { name == it + it } }
        (single.filter { it.length <= MAX_LENGTH } + pairs).distinct()
    }

    /** A random name, in lowercase ("moonlitkoi"). */
    fun random(): String = all.random().lowercase()
}
