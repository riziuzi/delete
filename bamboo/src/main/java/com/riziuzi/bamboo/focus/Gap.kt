package com.riziuzi.bamboo.focus

import android.content.Context
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.web.Choices

/** The minutes between two check-ins: one choice in Settings for every block, and a block of the plan can have its own. */
object Gap {
    const val KEY = "gap"

    fun now(ctx: Context): Int = fit(Choices.int(ctx, KEY, Rules.GAP))

    fun of(ctx: Context, item: PlanItem?): Int = item?.gap?.takeIf { it > 0 }?.let(::fit) ?: now(ctx)

    /** Only the distances that are offered ([Rules.GAPS]). */
    fun fit(minutes: Int): Int = minutes.takeIf { it in Rules.GAPS } ?: Rules.GAP
}
