package com.riziuzi.bamboo.ui

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * "Bamboo Facts" (handbook Ch 1): one short tip a day, so features are found one at a time instead of all on
 * Day 1. The order follows what a new student meets first; after the last one they start again.
 */
object BambooFacts {
    val ALL = listOf(
        "Each focus block is split into 30-minute sessions. When one ends, say which subject you studied and the bamboo grows.",
        "Your day lives in the Schedule (open the side panel with ☰). Planned blocks start by themselves at their time.",
        "You can plan a nap too: in the Schedule, tap Add a block and choose Nap.",
        "While you sleep, drag the timer to the left to make it shorter, down to a few seconds.",
        "On the alarm screen, “I'm waking up” gives one quiet minute to get into position. It is not a snooze.",
        "At a check-in, say “aaj ke liye bas” to end the block after that session.",
        "Tap the tag under the timer to choose what you are studying. Spoken answers are filed under the same tags.",
        "Want to see how the check-in works? Open the side panel and tap Try the check-in. Nothing is saved.",
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("facts", Context.MODE_PRIVATE)

    /** Day 0 is the first day Bamboo was opened. */
    fun dayIndex(ctx: Context, today: LocalDate = LocalDate.now()): Int {
        val p = prefs(ctx)
        val first = p.getString("firstDay", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: today.also { p.edit().putString("firstDay", it.toString()).apply() }
        return ChronoUnit.DAYS.between(first, today).toInt().coerceAtLeast(0)
    }

    fun today(ctx: Context): String? {
        val day = LocalDate.now().toString()
        if (prefs(ctx).getString("dismissedOn", null) == day) return null
        return ALL[dayIndex(ctx) % ALL.size]
    }

    fun dismiss(ctx: Context) {
        prefs(ctx).edit().putString("dismissedOn", LocalDate.now().toString()).apply()
    }
}

/** Today's fact as a soft card on the grove; tap anywhere on it to put it away until tomorrow. */
@Composable
fun FactCard(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var fact by remember { mutableStateOf(BambooFacts.today(ctx)) }
    AnimatedVisibility(fact != null, enter = fadeIn(tween(240)), exit = fadeOut(tween(200)), modifier = modifier) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.12f))
                .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(18.dp))
                .clickable {
                    BambooFacts.dismiss(ctx)
                    fact = null
                }
                .padding(horizontal = 16.dp, vertical = 12.dp).testTag("fact"),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Rounded.Spa, contentDescription = null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text("BAMBOO FACT", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.7f), letterSpacing = 0.8.sp)
                Text(fact.orEmpty(), fontSize = 14.sp, lineHeight = 20.sp, color = Color.White)
            }
            Icon(Icons.Rounded.Close, contentDescription = "Hide until tomorrow", tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
        }
    }
}
