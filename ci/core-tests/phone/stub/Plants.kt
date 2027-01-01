package com.riziuzi.bamboo.ui.plants
/** The names are the app's; the drawings are left out. */
class Species(val key: String, val name: String)
object PlantSpecies {
    val all = listOf(Species("jade-bamboo", "Jade Bamboo"), Species("emerald-puff", "Emerald Puff"), Species("moonpetal", "Moonpetal"), Species("fiddlehead-fern", "Fiddlehead Fern"), Species("lantern-lily", "Lantern Lily"), Species("cherry-blossom", "Cherry Blossom"))
    const val JADE_BAMBOO = 0; const val FIDDLEHEAD_FERN = 3
    fun of(i: Int) = all[i.coerceIn(0, all.lastIndex)]
}
