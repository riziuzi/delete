package com.riziuzi.bamboo.ui.plants

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlantShopTest {
    @Test
    fun everyBuiltPlantIsOfferedOnce() {
        // The six species (PlantSpecies.all; its drawings need Android, so the count is written here).
        assertEquals((0 until 6).toSet(), PlantShop.offers.map { it.index }.toSet())
        assertEquals(6, PlantShop.offers.size)
    }

    @Test
    fun bambooIsFreeTheFernIsEarnedTheRestCostCoins() {
        assertEquals(PlantShop.Unlock.FREE, PlantShop.offer(PlantSpecies.JADE_BAMBOO).unlock)
        assertEquals(PlantShop.Unlock.FIRST_SESSION, PlantShop.offer(PlantSpecies.FIDDLEHEAD_FERN).unlock)
        PlantShop.offers.filter { it.unlock == PlantShop.Unlock.COINS }.forEach { assertTrue(it.price > 0) }
        assertEquals(4, PlantShop.offers.count { it.unlock == PlantShop.Unlock.COINS })
    }

    @Test
    fun sortsNewestReleasedUnlockedOrUsedFirst() {
        val owned = listOf(0, 3, 1)
        val ownedAt = mapOf(0 to 10L, 3 to 30L, 1 to 20L)
        val usedAt = mapOf(0 to 50L, 1 to 40L)
        assertEquals(listOf(1, 3, 0), PlantShop.sorted(owned, PlantShop.Sort.RELEASED, ownedAt, usedAt))
        assertEquals(listOf(3, 1, 0), PlantShop.sorted(owned, PlantShop.Sort.UNLOCKED, ownedAt, usedAt))
        // Never used goes last.
        assertEquals(listOf(0, 1, 3), PlantShop.sorted(owned, PlantShop.Sort.RECENT, ownedAt, usedAt))
    }

    @Test
    fun aPlannedBlockGetsAnOwnedPlantAtRandom() {
        val owned = listOf(0, 3)
        val picks = (0L until 200L).map { PlantShop.randomOwned(owned, it) }.toSet()
        assertEquals(setOf(0, 3), picks)
        assertEquals(PlantShop.randomOwned(owned, 42L), PlantShop.randomOwned(owned, 42L))
        assertEquals(PlantSpecies.JADE_BAMBOO, PlantShop.randomOwned(emptyList(), 7L))
    }
}
