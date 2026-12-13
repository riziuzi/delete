package com.riziuzi.bamboo.world

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The world's rules (handbook Ch 4 and 8): the same seed always makes the same mountain and plants. */
class WorldRulesTest {
    private val seed = 20261211L

    @Test
    fun sameSeedSameMountain() {
        assertEquals(WorldRules.layout(seed, 105), WorldRules.layout(seed, 105))
        assertEquals(105, WorldRules.layout(seed, 105).size)
        // Another seed starts the spiral somewhere else.
        assertNotEquals(WorldRules.layout(seed, 105)[0].angle, WorldRules.layout(seed + 1, 105)[0].angle)
    }

    @Test
    fun plotsClimbTerraceByTerrace() {
        val spots = WorldRules.layout(seed, 105)
        assertEquals(105, WorldRules.perLevel(105).sum())
        // Levels never go down along the path, and every level is used.
        assertTrue(spots.zipWithNext().all { (a, b) -> b.level >= a.level })
        assertEquals((0 until WorldRules.LEVELS).toSet(), spots.map { it.level }.toSet())
        // Wider (lower) terraces hold more plots.
        val counts = WorldRules.perLevel(105)
        assertTrue(counts.toList().zipWithNext().all { (a, b) -> a >= b })
    }

    @Test
    fun varietyIsFixedBySeedAndSession() {
        val v = WorldRules.variety(seed, "block-1#0", verified = false)
        assertEquals(v, WorldRules.variety(seed, "block-1#0", verified = false))
        assertTrue(v in 0..2)
        assertEquals(WorldRules.GOLDEN, WorldRules.variety(seed, "block-1#0", verified = true))
        // Over many sessions all three tier-1 varieties appear, emerald most often.
        val counts = IntArray(3)
        for (i in 0 until 2000) counts[WorldRules.variety(seed, "b$i#0", false)]++
        assertTrue(counts.all { it > 0 })
        assertTrue(counts[0] > counts[1] && counts[1] > counts[2])
    }

    @Test
    fun firstFinishedSessionIsTheMother() {
        val plants = WorldRules.plants(
            seed,
            listOf(SessionMark("b#1", 2_000, false), SessionMark("b#0", 1_000, true), SessionMark("c#0", 3_000, false)),
        )
        assertEquals(listOf(true, false, false), plants.map { it.mother })
        assertEquals(WorldRules.GOLDEN, plants[0].variety)
    }

    @Test
    fun dayIndexCountsFromTheFirstDay() {
        val first = LocalDate.parse("2026-12-01")
        assertEquals(0, WorldRules.dayIndex(first, first))
        assertEquals(10, WorldRules.dayIndex(first, LocalDate.parse("2026-12-11")))
    }

    @Test
    fun savePointRoundTrip() {
        val saved = Checkpoint.Saved("2026-12-09", 3, mapOf(0 to listOf(Plant(true, 0), Plant(false, 2)), 4 to listOf(Plant(true, 3))))
        val text = Checkpoint.encode(saved)
        assertEquals("v1;2026-12-09;3;0=M0s2,4=M3", text)
        assertEquals(saved, Checkpoint.decode(text))
        assertEquals(Checkpoint.EMPTY, Checkpoint.decode(Checkpoint.encode(Checkpoint.EMPTY)))
    }

    @Test
    fun unreadableSavePointIsIgnored() {
        assertEquals(Checkpoint.EMPTY, Checkpoint.decode(null))
        assertEquals(Checkpoint.EMPTY, Checkpoint.decode("garbage"))
        assertEquals(Checkpoint.EMPTY, Checkpoint.decode("v1;2026-12-09;1;0=X9"))
        assertEquals(Checkpoint.EMPTY, Checkpoint.decode("v1;2026-12-09;x;0=M0"))
        assertEquals(Checkpoint.EMPTY, Checkpoint.decode("v1;2026-12-09;0=M0"))
        assertEquals(Checkpoint.EMPTY, Checkpoint.decode("v2;2026-12-09;1;0=M0"))
    }
}
