package com.riziuzi.utho.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The one switch for a customer build. Everything marked with [DevTag] (Testing & diagnostics and the test
 * tools in it) is hidden when [CUSTOMER] is true. Set it to true before sending the app to students.
 */
object Release {
    const val CUSTOMER = false

    /** Show developer and test items. */
    val dev: Boolean get() = !CUSTOMER
}

/** The orange "DEV" label on every item that goes before the customer release. */
@Composable
fun DevTag(modifier: Modifier = Modifier) {
    Box(
        modifier.height(20.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFFE8710A)).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) { Text("DEV", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}
