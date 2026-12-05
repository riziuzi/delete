package com.riziuzi.utho.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// Generated from the board's icons and drawings (utho-board/gen). Do not edit by hand.
// Icons are drawn in black and tinted where they are used; drawings take the palette.

object UIcons {
    val today: ImageVector by lazy {
        ImageVector.Builder("today", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(addPathNodes("M8,12a4,4 0 1,0 8,0a4,4 0 1,0 -8,0z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M12 2v2M12 20v2M2 12h2M20 12h2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val journal: ImageVector by lazy {
        ImageVector.Builder("journal", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(addPathNodes("M5 4h11a3 3 0 0 1 3 3v13H8a3 3 0 0 1-3-3z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            addPath(addPathNodes("M9 9h6M9 13h4"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()
    }
    val progress: ImageVector by lazy {
        ImageVector.Builder("progress", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(addPathNodes("M5 20V12M12 20V5M19 20v-9"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val you: ImageVector by lazy {
        ImageVector.Builder("you", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(addPathNodes("M8,8a4,4 0 1,0 8,0a4,4 0 1,0 -8,0z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M4 21c1.5-4 4.5-6 8-6s6.5 2 8 6"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val mic: ImageVector by lazy {
        ImageVector.Builder("mic", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(addPathNodes("M12,3h0a3,3 0 0 1 3,3v6a3,3 0 0 1 -3,3h-0a3,3 0 0 1 -3,-3v-6a3,3 0 0 1 3,-3z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M5 11a7 7 0 0 0 14 0M12 18v3"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val chev: ImageVector by lazy {
        ImageVector.Builder("chev", 20.dp, 20.dp, 24f, 24f).apply {
            addPath(addPathNodes("M9 6l6 6-6 6"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()
    }
    val back: ImageVector by lazy {
        ImageVector.Builder("back", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(addPathNodes("M15 6l-6 6 6 6"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()
    }
    val check: ImageVector by lazy {
        ImageVector.Builder("check", 20.dp, 20.dp, 24f, 24f).apply {
            addPath(addPathNodes("M5 12l5 5 9-10"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2.4f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()
    }
    val play: ImageVector by lazy {
        ImageVector.Builder("play", 22.dp, 22.dp, 24f, 24f).apply {
            addPath(addPathNodes("M8 5v14l11-7z"), fill = SolidColor(Color(0xFF000000)))
        }.build()
    }
    val alarm: ImageVector by lazy {
        ImageVector.Builder("alarm", 22.dp, 22.dp, 24f, 24f).apply {
            addPath(addPathNodes("M5,13a7,7 0 1,0 14,0a7,7 0 1,0 -14,0z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M12 10v3l2 2M5 4L3 6M19 4l2 2"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val bell: ImageVector by lazy {
        ImageVector.Builder("bell", 18.dp, 18.dp, 24f, 24f).apply {
            addPath(addPathNodes("M6 16V11a6 6 0 0 1 12 0v5l2 2H4z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M10 20a2 2 0 0 0 4 0"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val pencil: ImageVector by lazy {
        ImageVector.Builder("pencil", 16.dp, 16.dp, 24f, 24f).apply {
            addPath(addPathNodes("M4 20h4L19 9l-4-4L4 16z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()
    }
    val sun: ImageVector by lazy {
        ImageVector.Builder("sun", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(addPathNodes("M4 18h16M7 18a5 5 0 0 1 10 0M12 7v3M5.6 10.6l1.8 1.4M18.4 10.6l-1.8 1.4"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val speaker: ImageVector by lazy {
        ImageVector.Builder("speaker", 18.dp, 18.dp, 24f, 24f).apply {
            addPath(addPathNodes("M4 10v4h4l5 4V6L8 10z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            addPath(addPathNodes("M16.5 9a4 4 0 0 1 0 6M19 6.5a7.5 7.5 0 0 1 0 11"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()
    }
    val pause: ImageVector by lazy {
        ImageVector.Builder("pause", 22.dp, 22.dp, 24f, 24f).apply {
            addPath(addPathNodes("M7.5,5h1a1.5,1.5 0 0 1 1.5,1.5v11a1.5,1.5 0 0 1 -1.5,1.5h-1a1.5,1.5 0 0 1 -1.5,-1.5v-11a1.5,1.5 0 0 1 1.5,-1.5z"), fill = SolidColor(Color(0xFF000000)))
            addPath(addPathNodes("M15.5,5h1a1.5,1.5 0 0 1 1.5,1.5v11a1.5,1.5 0 0 1 -1.5,1.5h-1a1.5,1.5 0 0 1 -1.5,-1.5v-11a1.5,1.5 0 0 1 1.5,-1.5z"), fill = SolidColor(Color(0xFF000000)))
        }.build()
    }
    val stop: ImageVector by lazy {
        ImageVector.Builder("stop", 20.dp, 20.dp, 24f, 24f).apply {
            addPath(addPathNodes("M8,6h8a2,2 0 0 1 2,2v8a2,2 0 0 1 -2,2h-8a2,2 0 0 1 -2,-2v-8a2,2 0 0 1 2,-2z"), fill = SolidColor(Color(0xFF000000)))
        }.build()
    }
    val flip: ImageVector by lazy {
        ImageVector.Builder("flip", 20.dp, 20.dp, 24f, 24f).apply {
            addPath(addPathNodes("M4.5,15h15a1.5,1.5 0 0 1 1.5,1.5v2a1.5,1.5 0 0 1 -1.5,1.5h-15a1.5,1.5 0 0 1 -1.5,-1.5v-2a1.5,1.5 0 0 1 1.5,-1.5z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            addPath(addPathNodes("M8 4h8M12 4v7m-3-3l3 3 3-3"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()
    }
    val keyboard: ImageVector by lazy {
        ImageVector.Builder("keyboard", 20.dp, 20.dp, 24f, 24f).apply {
            addPath(addPathNodes("M5,6h14a2,2 0 0 1 2,2v8a2,2 0 0 1 -2,2h-14a2,2 0 0 1 -2,-2v-8a2,2 0 0 1 2,-2z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M7 10h.01M11 10h.01M15 10h.01M7 14h10"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val lock: ImageVector by lazy {
        ImageVector.Builder("lock", 20.dp, 20.dp, 24f, 24f).apply {
            addPath(addPathNodes("M7,11h10a2,2 0 0 1 2,2v5a2,2 0 0 1 -2,2h-10a2,2 0 0 1 -2,-2v-5a2,2 0 0 1 2,-2z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M8 11V8a4 4 0 0 1 8 0v3"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val battery: ImageVector by lazy {
        ImageVector.Builder("battery", 22.dp, 14.dp, 26f, 14f).apply {
            addPath(addPathNodes("M4,1h15a3,3 0 0 1 3,3v6a3,3 0 0 1 -3,3h-15a3,3 0 0 1 -3,-3v-6a3,3 0 0 1 3,-3z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Butt, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M4.5,3h11a1.5,1.5 0 0 1 1.5,1.5v5a1.5,1.5 0 0 1 -1.5,1.5h-11a1.5,1.5 0 0 1 -1.5,-1.5v-5a1.5,1.5 0 0 1 1.5,-1.5z"), fill = SolidColor(Color(0xFF000000)))
            addPath(addPathNodes("M24 5v4"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val wifi: ImageVector by lazy {
        ImageVector.Builder("wifi", 16.dp, 16.dp, 24f, 24f).apply {
            addPath(addPathNodes("M2 9a15 15 0 0 1 20 0M5.5 12.5a10 10 0 0 1 13 0M9 16a5 5 0 0 1 6 0"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M12 19.5h.01"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val signal: ImageVector by lazy {
        ImageVector.Builder("signal", 16.dp, 16.dp, 24f, 24f).apply {
            addPath(addPathNodes("M3 20h3v-4H3zM9 20h3v-8H9zM15 20h3V8h-3zM21 20h-1V4h1z"), fill = SolidColor(Color(0xFF000000)))
        }.build()
    }
    val cal: ImageVector by lazy {
        ImageVector.Builder("cal", 20.dp, 20.dp, 24f, 24f).apply {
            addPath(addPathNodes("M6,5h12a2,2 0 0 1 2,2v11a2,2 0 0 1 -2,2h-12a2,2 0 0 1 -2,-2v-11a2,2 0 0 1 2,-2z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M4 10h16M9 3v4M15 3v4"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val close: ImageVector by lazy {
        ImageVector.Builder("close", 22.dp, 22.dp, 24f, 24f).apply {
            addPath(addPathNodes("M6 6l12 12M18 6L6 18"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val send: ImageVector by lazy {
        ImageVector.Builder("send", 20.dp, 20.dp, 24f, 24f).apply {
            addPath(addPathNodes("M3 20l18-8L3 4l3 8z"), fill = SolidColor(Color(0xFF000000)))
        }.build()
    }
    val camera: ImageVector by lazy {
        ImageVector.Builder("camera", 20.dp, 20.dp, 24f, 24f).apply {
            addPath(addPathNodes("M4 8h3l2-3h6l2 3h3v11H4z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            addPath(addPathNodes("M8.5,13a3.5,3.5 0 1,0 7,0a3.5,3.5 0 1,0 -7,0z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()
    }
    val torch: ImageVector by lazy {
        ImageVector.Builder("torch", 20.dp, 20.dp, 24f, 24f).apply {
            addPath(addPathNodes("M7 3h10v4l-3 4v10h-4V11L7 7z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()
    }
    val bt: ImageVector by lazy {
        ImageVector.Builder("bt", 20.dp, 20.dp, 24f, 24f).apply {
            addPath(addPathNodes("M7 7l10 10-5 4V3l5 4L7 17"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()
    }
    val moon: ImageVector by lazy {
        ImageVector.Builder("moon", 20.dp, 20.dp, 24f, 24f).apply {
            addPath(addPathNodes("M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()
    }
    val leaf: ImageVector by lazy {
        ImageVector.Builder("leaf", 20.dp, 20.dp, 24f, 24f).apply {
            addPath(addPathNodes("M5 19c0-8 5-13 14-14-1 9-6 14-14 14zM5 19l7-7"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()
    }
    val plus: ImageVector by lazy {
        ImageVector.Builder("plus", 20.dp, 20.dp, 24f, 24f).apply {
            addPath(addPathNodes("M12 5v14M5 12h14"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2.4f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val minus: ImageVector by lazy {
        ImageVector.Builder("minus", 20.dp, 20.dp, 24f, 24f).apply {
            addPath(addPathNodes("M5 12h14"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 2.4f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val faceGreat: ImageVector by lazy {
        ImageVector.Builder("face_great", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(addPathNodes("M3,12a9,9 0 1,0 18,0a9,9 0 1,0 -18,0z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M9 10h.01M15 10h.01"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M8 14c1.2 2.2 6.8 2.2 8 0"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val faceGood: ImageVector by lazy {
        ImageVector.Builder("face_good", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(addPathNodes("M3,12a9,9 0 1,0 18,0a9,9 0 1,0 -18,0z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M9 10h.01M15 10h.01"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M8.5 14.5c1 1.2 6 1.2 7 0"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val faceOkay: ImageVector by lazy {
        ImageVector.Builder("face_okay", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(addPathNodes("M3,12a9,9 0 1,0 18,0a9,9 0 1,0 -18,0z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M9 10h.01M15 10h.01"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M8.5 15h7"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val faceTired: ImageVector by lazy {
        ImageVector.Builder("face_tired", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(addPathNodes("M3,12a9,9 0 1,0 18,0a9,9 0 1,0 -18,0z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M9 10h.01M15 10h.01"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M8.5 16c1-1 6-1 7 0"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
    val faceBad: ImageVector by lazy {
        ImageVector.Builder("face_bad", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(addPathNodes("M3,12a9,9 0 1,0 18,0a9,9 0 1,0 -18,0z"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M9 10h.01M15 10h.01"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M8 17c1.2-2.4 6.8-2.4 8 0"), fill = null, stroke = SolidColor(Color(0xFF000000)), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()
    }
}

object UDrawings {
    fun faceDownPhone(c: UthoPalette): ImageVector =
        ImageVector.Builder("faceDownPhone", 120.dp, 84.dp, 120f, 84f).apply {
            addPath(addPathNodes("M7,66h106a3,3 0 0 1 3,3v4a3,3 0 0 1 -3,3h-106a3,3 0 0 1 -3,-3v-4a3,3 0 0 1 3,-3z"), fill = SolidColor(Color(0xFFD8D4CA)))
            addPath(addPathNodes("M27,52h66a5,5 0 0 1 5,5v2a5,5 0 0 1 -5,5h-66a5,5 0 0 1 -5,-5v-2a5,5 0 0 1 5,-5z"), fill = SolidColor(c.ink))
            addPath(addPathNodes("M31.5,55h57a1.5,1.5 0 0 1 1.5,1.5v0a1.5,1.5 0 0 1 -1.5,1.5h-57a1.5,1.5 0 0 1 -1.5,-1.5v-0a1.5,1.5 0 0 1 1.5,-1.5z"), fill = SolidColor(Color(0xFF4A4C60)))
            addPath(addPathNodes("M60 10v26M50 28l10 10 10-10"), fill = null, stroke = SolidColor(c.muted), strokeLineWidth = 3f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()

    fun standPhone(c: UthoPalette): ImageVector =
        ImageVector.Builder("standPhone", 120.dp, 84.dp, 120f, 84f).apply {
            addPath(addPathNodes("M7,74h106a3,3 0 0 1 3,3v2a3,3 0 0 1 -3,3h-106a3,3 0 0 1 -3,-3v-2a3,3 0 0 1 3,-3z"), fill = SolidColor(Color(0xFFD8D4CA)))
            addPath(addPathNodes("M48 74l14-26h8l-10 26z"), fill = SolidColor(Color(0xFFB9B4A8)))
            addGroup(rotate = -8f, pivotX = 59f, pivotY = 37f)
            addPath(addPathNodes("M49,6h20a7,7 0 0 1 7,7v48a7,7 0 0 1 -7,7h-20a7,7 0 0 1 -7,-7v-48a7,7 0 0 1 7,-7z"), fill = SolidColor(c.ink))
            clearGroup()
            addPath(addPathNodes("M54,13a3,3 0 1,0 6,0a3,3 0 1,0 -6,0z"), fill = SolidColor(Color(0xFF8FA0FF)))
        }.build()

    fun flipPhone(c: UthoPalette): ImageVector =
        ImageVector.Builder("flipPhone", 300.dp, 220.dp, 300f, 220f).apply {
            addPath(addPathNodes("M5,196h290a5,5 0 0 1 5,5v0a5,5 0 0 1 -5,5h-290a5,5 0 0 1 -5,-5v-0a5,5 0 0 1 5,-5z"), fill = SolidColor(c.line))
            addPath(addPathNodes("M70,174h160a8,8 0 0 1 8,8v6a8,8 0 0 1 -8,8h-160a8,8 0 0 1 -8,-8v-6a8,8 0 0 1 8,-8z"), fill = SolidColor(c.ink))
            addPath(addPathNodes("M88,167h38a4,4 0 0 1 4,4v2a4,4 0 0 1 -4,4h-38a4,4 0 0 1 -4,-4v-2a4,4 0 0 1 4,-4z"), fill = SolidColor(c.ink))
            addGroup(rotate = -28f, pivotX = 140f, pivotY = 82f)
            addPath(addPathNodes("M112,10h56a16,16 0 0 1 16,16v116a16,16 0 0 1 -16,16h-56a16,16 0 0 1 -16,-16v-116a16,16 0 0 1 16,-16z"), fill = SolidColor(c.surf), stroke = SolidColor(c.afill), strokeLineWidth = 3f, strokeLineCap = StrokeCap.Butt, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M116,30h48a8,8 0 0 1 8,8v24a8,8 0 0 1 -8,8h-48a8,8 0 0 1 -8,-8v-24a8,8 0 0 1 8,-8z"), fill = SolidColor(c.acont))
            clearGroup()
            addPath(addPathNodes("M214 34 C 268 70, 268 132, 222 160"), fill = null, stroke = SolidColor(c.sectext), strokeLineWidth = 4f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
            addPath(addPathNodes("M222 160 l 16 -2 M222 160 l 4 -15"), fill = null, stroke = SolidColor(c.sectext), strokeLineWidth = 4f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Miter)
        }.build()

}
