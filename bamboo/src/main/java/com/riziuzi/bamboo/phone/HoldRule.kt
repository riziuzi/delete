package com.riziuzi.bamboo.phone

import kotlin.math.ceil

/** The slide of the page over a blocked app: how far the knob is, and how long it was held at the right edge. */
internal class HoldRule {
    private var raw = 0f
    private var there = false

    /** Where the knob stands, 0..1. */
    val at: Float get() = if (there) 1f else raw.coerceIn(0f, 1f)
    val atEnd: Boolean get() = there

    /** The seconds it was held so far. */
    var held = 0f
        private set
    val left: Int get() = ceil(SECONDS - held).toInt().coerceAtLeast(0)
    val done: Boolean get() = held >= SECONDS

    /** The finger moved by [d], a part of the whole way. Once at the edge the knob stays there, until the finger is clearly back. */
    fun drag(d: Float) {
        if (done) return
        raw = (raw + d).coerceIn(0f, 2f)
        if (raw >= END) there = true else if (there && raw < BACK) { there = false; held = 0f }
    }

    fun hold(seconds: Float) { if (there) held = (held + seconds).coerceAtMost(SECONDS) }

    /** The finger is gone: it begins again from the start. */
    fun letGo() { if (!done) { raw = 0f; there = false; held = 0f } }

    companion object {
        const val SECONDS = 10f
        private const val END = .97f
        private const val BACK = .7f
    }
}
