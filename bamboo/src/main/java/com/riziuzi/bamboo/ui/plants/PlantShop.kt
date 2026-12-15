package com.riziuzi.bamboo.ui.plants

import android.content.Context
import com.riziuzi.bamboo.core.Ids
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.CoinRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.ZoneId

/**
 * Which plants the student has, and how the others are earned (final home, requirements C1–C10).
 * Jade Bamboo is there from the start; the Fiddlehead Fern is earned by the first finished study session; the rest
 * are bought with coins. One block grows one plant: a planned block's plant is assigned at random from the owned ones,
 * a block started by hand grows the plant chosen in the plant sheet.
 */
object PlantShop {

    enum class Unlock { FREE, FIRST_SESSION, COINS }

    /** A plant on the shelf: its place in [PlantSpecies.all], how it is earned, its price, and its release order. */
    data class Offer(val index: Int, val unlock: Unlock, val price: Int, val released: Int) {
        val species: Species get() = PlantSpecies.of(index)
    }

    /** Release order is the order the species were made; the newest is shown first under "New released". */
    val offers: List<Offer> = listOf(
        Offer(PlantSpecies.JADE_BAMBOO, Unlock.FREE, 0, released = 1),
        Offer(PlantSpecies.FIDDLEHEAD_FERN, Unlock.FIRST_SESSION, 0, released = 2),
        Offer(1, Unlock.COINS, 120, released = 3), // Emerald Puff
        Offer(2, Unlock.COINS, 200, released = 4), // Moonpetal
        Offer(4, Unlock.COINS, 250, released = 5), // Lantern Lily
        Offer(5, Unlock.COINS, 300, released = 6), // Cherry Blossom
    )

    fun offer(index: Int): Offer = offers.firstOrNull { it.index == index } ?: offers.first()

    enum class Sort(val label: String) { RELEASED("New released"), UNLOCKED("New unlocked"), RECENT("Recently used") }

    /** The student's shelf: owned plants (with when they were unlocked), when each was last used, the chosen one. */
    data class Shelf(val ownedAt: Map<Int, Long>, val usedAt: Map<Int, Long>, val chosen: Int, val sort: Sort) {
        fun owns(index: Int) = index in ownedAt
        val owned: List<Int> get() = sorted(ownedAt.keys.toList(), sort, ownedAt, usedAt)
        val locked: List<Offer> get() = offers.filter { it.index !in ownedAt }.sortedBy { it.released }
    }

    /** Pure: [indices] in the order [sort] asks for (newest first; never-used plants last under Recently used). */
    fun sorted(indices: List<Int>, sort: Sort, ownedAt: Map<Int, Long>, usedAt: Map<Int, Long>): List<Int> = when (sort) {
        Sort.RELEASED -> indices.sortedByDescending { offer(it).released }
        Sort.UNLOCKED -> indices.sortedWith(compareByDescending<Int> { ownedAt[it] ?: 0L }.thenByDescending { offer(it).released })
        Sort.RECENT -> indices.sortedWith(compareByDescending<Int> { usedAt[it] ?: 0L }.thenByDescending { offer(it).released })
    }

    /** Pure: a random owned plant for a new planned block (the same [seed] gives the same plant). */
    fun randomOwned(owned: Collection<Int>, seed: Long): Int {
        val list = owned.sorted().ifEmpty { listOf(PlantSpecies.JADE_BAMBOO) }
        // SplitMix64: neighbouring seeds give unrelated picks (java.util.Random's first draw does not).
        var z = seed + -0x61c8864680b583ebL
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        z = z xor (z ushr 31)
        return list[Math.floorMod(z, list.size.toLong()).toInt()]
    }

    // ---------------- the stored shelf ----------------

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("plants", Context.MODE_PRIVATE)
    private val shelf = MutableStateFlow<Shelf?>(null)

    fun state(ctx: Context): StateFlow<Shelf?> {
        if (shelf.value == null) shelf.value = read(ctx)
        return shelf
    }

    fun now(ctx: Context): Shelf = state(ctx).value ?: read(ctx)

    private fun read(ctx: Context): Shelf {
        val p = prefs(ctx)
        val owned = HashMap<Int, Long>()
        val used = HashMap<Int, Long>()
        PlantSpecies.all.indices.forEach { i ->
            p.getLong("owned:$i", 0L).takeIf { it > 0L }?.let { owned[i] = it }
            p.getLong("used:$i", 0L).takeIf { it > 0L }?.let { used[i] = it }
        }
        if (owned.isEmpty()) {
            // The first time: Jade Bamboo is the student's.
            val t = System.currentTimeMillis()
            owned[PlantSpecies.JADE_BAMBOO] = t
            p.edit().putLong("owned:${PlantSpecies.JADE_BAMBOO}", t).apply()
        }
        val chosen = p.getInt("chosen", PlantSpecies.JADE_BAMBOO).takeIf { it in owned } ?: PlantSpecies.JADE_BAMBOO
        val sort = runCatching { Sort.valueOf(p.getString("sort", null) ?: "") }.getOrDefault(Sort.UNLOCKED)
        return Shelf(owned, used, chosen, sort)
    }

    private fun write(ctx: Context, s: Shelf) {
        shelf.value = s
    }

    /** The plant for the next block started by hand. */
    fun choose(ctx: Context, index: Int) {
        val s = now(ctx)
        if (!s.owns(index)) return
        prefs(ctx).edit().putInt("chosen", index).apply()
        write(ctx, s.copy(chosen = index))
    }

    fun setSort(ctx: Context, sort: Sort) {
        prefs(ctx).edit().putString("sort", sort.name).apply()
        write(ctx, now(ctx).copy(sort = sort))
    }

    /** A block with [index] has started (for "Recently used"). */
    fun markUsed(ctx: Context, index: Int) {
        val t = System.currentTimeMillis()
        prefs(ctx).edit().putLong("used:$index", t).apply()
        val s = now(ctx)
        write(ctx, s.copy(usedAt = s.usedAt + (index to t)))
    }

    private fun own(ctx: Context, index: Int) {
        val t = System.currentTimeMillis()
        prefs(ctx).edit().putLong("owned:$index", t).apply()
        val s = now(ctx)
        write(ctx, s.copy(ownedAt = s.ownedAt + (index to t)))
    }

    sealed interface Bought {
        data object Done : Bought
        data class Short(val missing: Int) : Bought
        data object NotForSale : Bought
    }

    /** Buys a plant with coins (a negative coin entry, so the balance and history stay one list). */
    suspend fun buy(ctx: Context, index: Int): Bought {
        val o = offer(index)
        if (o.unlock != Unlock.COINS) return Bought.NotForSale
        if (now(ctx).owns(index)) return Bought.Done
        val dao = BambooDb.get(ctx).dao()
        val coins = dao.coinsNow()
        if (coins < o.price) return Bought.Short(o.price - coins)
        val t = System.currentTimeMillis()
        dao.insertCoin(
            CoinRow(
                id = Ids.new(), amount = -o.price, reason = "Plant · ${o.species.name}", refId = "plant:$index",
                habitDay = Rules.habitDay(t, ZoneId.systemDefault()).toString(), createdAtUtc = t, ruleVersion = Rules.VERSION,
            ),
        )
        own(ctx, index)
        choose(ctx, index)
        return Bought.Done
    }

    /**
     * The first finished study session earns the Fiddlehead Fern. Returns true only the moment it is earned
     * (so the note shows once).
     */
    suspend fun checkFirstSession(ctx: Context): Boolean {
        if (now(ctx).owns(PlantSpecies.FIDDLEHEAD_FERN)) return false
        if (BambooDb.get(ctx).dao().completedFocusCount() < 1) return false
        own(ctx, PlantSpecies.FIDDLEHEAD_FERN)
        return true
    }
}
