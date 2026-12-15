package com.riziuzi.bamboo.ui.plants

import androidx.compose.ui.graphics.Color

/** The species that are built so far. Their place in [all] is the number a plant on the island stores. */
object PlantSpecies {
    val EMERALD_PUFF = CanopyTree("emerald-puff", "Emerald Puff", CanopyPalette.EMERALD)

    /** The first (pink) tree, kept as the Cherry Blossom species to come. */
    val CHERRY_BLOSSOM = CanopyTree("cherry-blossom", "Cherry Blossom", CanopyPalette.BLOSSOM)

    /** Every built species. A block stores its plant as a place in this list, so new species only go at the end. */
    val all: List<Species> = listOf(JadeBamboo, EMERALD_PUFF, Moonpetal, FiddleheadFern, LanternLily, CHERRY_BLOSSOM)

    const val JADE_BAMBOO = 0
    const val FIDDLEHEAD_FERN = 3

    fun of(index: Int): Species = all[index.coerceIn(0, all.lastIndex)]

    /** The sky each species is shown against in the Tree lab (top, bottom). */
    fun sky(s: Species): List<Color> = when (s) {
        JadeBamboo -> listOf(Color(0xFF6F8F84), Color(0xFF3D554B))
        Moonpetal -> listOf(Color(0xFF221F48), Color(0xFF0D0C22))
        LanternLily -> listOf(Color(0xFF34406A), Color(0xFF181D35))
        FiddleheadFern -> listOf(Color(0xFF5E7F72), Color(0xFF36493F))
        else -> listOf(Color(0xFF6C8C9C), Color(0xFF3F5866))
    }
}
