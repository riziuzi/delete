package com.riziuzi.bamboo.rest

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Not a check: draws the widget in every state, open and closed, to PNGs (for the page that offers it and the list of widgets). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class WidgetFrames {
    @Test fun draw() {
        val root = System.getenv("PLANT_FRAMES")?.let { File(it, "widget").apply { mkdirs() } }
        assumeTrue(root != null)
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val px = 6f
        for (kind in NextKind.entries) for (on in listOf(true, false)) {
            val b = NextFace.well(ctx, px, NextWidget.sample(kind)).copy(Bitmap.Config.ARGB_8888, true)
            val lid = NextFace.lid(ctx, px, 64, on)
            Canvas(b).drawBitmap(lid, if (on) 3 * px else b.width - lid.width - 3 * px, (b.height - lid.height) / 2f, null)
            File(root, "${kind.name.lowercase()}-${if (on) "open" else "closed"}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** Not a check: the pictures of res/drawable-nodpi/widget_button_*.webp come from here (then bamboo/tools/widget_buttons.py). */
    @Test fun buttons() {
        val root = System.getenv("WIDGET_BUTTONS")?.let { File(it).apply { mkdirs() } }
        assumeTrue(root != null)
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        fun save(b: Bitmap, n: String) = File(root, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        for (p in 0..100) save(NextFace.lid(ctx, 3.5f, p, true), "$p")
        save(NextFace.lid(ctx, 3.5f, 0, false), "off")
    }

    /** The home screen turns the button by itself: both faces lie in the one drawable it gets, and it needs no answer from the app. */
    @Test fun theButtonTurnsWithoutTheApp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        fun face(d: android.graphics.drawable.Drawable, vararg s: Int): Bitmap = Bitmap.createBitmap(63, 52, Bitmap.Config.ARGB_8888).also { d.state = s; d.setBounds(0, 0, 63, 52); d.draw(Canvas(it)) }
        val v = NextWidget.views(ctx, 40, NextWidget.sample(NextKind.NEXT)).apply(ctx, android.widget.FrameLayout(ctx))
        val s = v.findViewById<android.widget.Switch>(com.riziuzi.bamboo.R.id.next_lid)
        val d = s.thumbDrawable
        val dp = ctx.resources.displayMetrics.density
        org.junit.Assert.assertEquals(630 * dp, d.intrinsicWidth.toFloat(), 1f)
        org.junit.Assert.assertEquals(520 * dp, d.intrinsicHeight.toFloat(), 1f)
        val on = face(d)
        val off = face(d, android.R.attr.state_checked)
        val g = on.getPixel(50, 10); val e = off.getPixel(50, 10)
        org.junit.Assert.assertTrue("green while on", android.graphics.Color.green(g) > android.graphics.Color.red(g) + 60)
        org.junit.Assert.assertTrue("grey while off", kotlin.math.abs(android.graphics.Color.green(e) - android.graphics.Color.red(e)) < 30)
        // Every share has a face of its own.
        org.junit.Assert.assertEquals(101, (0..100).map { NextWidget.button(ctx, it) }.filter { it != 0 }.toSet().size)
    }

    /** The widget is calm: no part of it moves, and every state says its one word, also to a screen reader. */
    @Test fun nothingMoves() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        com.riziuzi.bamboo.web.Choices.setTime(ctx, "offuntil", 0L)
        fun all(v: android.view.View): List<android.view.View> = listOf(v) + ((v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } } ?: emptyList())
        for (kind in NextKind.entries) {
            val up = NextWidget.sample(kind)
            org.junit.Assert.assertEquals(kind, up.kind)
            val v = NextWidget.views(ctx, 40, up).apply(ctx, android.widget.FrameLayout(ctx))
            org.junit.Assert.assertTrue(all(v).none { it is android.widget.ViewFlipper })
            org.junit.Assert.assertEquals(up.word, v.findViewById<android.view.View>(com.riziuzi.bamboo.R.id.next_go).contentDescription)
        }
    }
}
