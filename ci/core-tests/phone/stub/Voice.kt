@file:Suppress("UNUSED_PARAMETER", "unused")
package com.riziuzi.bamboo.voice
object Earcons { const val DEFAULT = "water"; fun play(c: android.content.Context, open: Boolean, key: String = DEFAULT, then: (() -> Unit)? = null) { then?.invoke() } }
