package com.riziuzi.utho.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Generated from the board (utho-board/gen/theme.py): light and dark, five accent colours. Do not edit by hand.
@Immutable
data class UthoPalette(
    val dark: Boolean,
    val bg: Color,
    val surf: Color,
    val ink: Color,
    val muted: Color,
    val body: Color,
    val line: Color,
    val out: Color,
    val n2: Color,
    val n3: Color,
    val knob: Color,
    val muted2: Color,
    val seccont: Color,
    val secborder: Color,
    val sectext: Color,
    val secfill: Color,
    val okcont: Color,
    val oktext: Color,
    val afill: Color,
    val atext: Color,
    val acont: Color,
    val acont2: Color,
    val adeep: Color,
    val aonm: Color,
    val n4: Color,
    val h1: Color,
    val h2: Color,
    val h3: Color,
)

object Palettes {
    val accents = listOf("indigo", "teal", "plum", "rose", "ocean")
    fun of(dark: Boolean, accent: String): UthoPalette = when ((if (dark) "d-" else "l-") + accent) {
        "l-indigo" -> UthoPalette(false, bg = Color(0xFFF6F5F1), surf = Color(0xFFFFFFFF), ink = Color(0xFF1B1B1F), muted = Color(0xFF5F5E66), body = Color(0xFF45444B), line = Color(0xFFE4E2DC), out = Color(0xFFC9C6BE), n2 = Color(0xFFECEAE4), n3 = Color(0xFFE1DED7), knob = Color(0xFF7A7880), muted2 = Color(0xFF8A8890), seccont = Color(0xFFFDF0E1), secborder = Color(0xFFF2D9BC), sectext = Color(0xFFA4520A), secfill = Color(0xFFA4520A), okcont = Color(0xFFE4F2E7), oktext = Color(0xFF1E6B34), afill = Color(0xFF3443C4), atext = Color(0xFF3443C4), acont = Color(0xFFECEEFB), acont2 = Color(0xFFD5D8F2), adeep = Color(0xFF2A3591), aonm = Color(0xFFE3E6FF), n4 = Color(0xFFDCDEF2), h1 = Color(0xFFD8DCF7), h2 = Color(0xFFAEB6EF), h3 = Color(0xFF6F7BDB))
        "l-teal" -> UthoPalette(false, bg = Color(0xFFF6F5F1), surf = Color(0xFFFFFFFF), ink = Color(0xFF1B1B1F), muted = Color(0xFF5F5E66), body = Color(0xFF45444B), line = Color(0xFFE4E2DC), out = Color(0xFFC9C6BE), n2 = Color(0xFFECEAE4), n3 = Color(0xFFE1DED7), knob = Color(0xFF7A7880), muted2 = Color(0xFF8A8890), seccont = Color(0xFFFDF0E1), secborder = Color(0xFFF2D9BC), sectext = Color(0xFFA4520A), secfill = Color(0xFFA4520A), okcont = Color(0xFFE4F2E7), oktext = Color(0xFF1E6B34), afill = Color(0xFF00696B), atext = Color(0xFF00696B), acont = Color(0xFFE8F2F2), acont2 = Color(0xFFCCE1E1), adeep = Color(0xFF005456), aonm = Color(0xFFE0EDED), n4 = Color(0xFFD4E5E6), h1 = Color(0xFFCCE1E1), h2 = Color(0xFF94C0C1), h3 = Color(0xFF479394))
        "l-plum" -> UthoPalette(false, bg = Color(0xFFF6F5F1), surf = Color(0xFFFFFFFF), ink = Color(0xFF1B1B1F), muted = Color(0xFF5F5E66), body = Color(0xFF45444B), line = Color(0xFFE4E2DC), out = Color(0xFFC9C6BE), n2 = Color(0xFFECEAE4), n3 = Color(0xFFE1DED7), knob = Color(0xFF7A7880), muted2 = Color(0xFF8A8890), seccont = Color(0xFFFDF0E1), secborder = Color(0xFFF2D9BC), sectext = Color(0xFFA4520A), secfill = Color(0xFFA4520A), okcont = Color(0xFFE4F2E7), oktext = Color(0xFF1E6B34), afill = Color(0xFF7B3FA0), atext = Color(0xFF7B3FA0), acont = Color(0xFFF3EEF6), acont2 = Color(0xFFE5D9EC), adeep = Color(0xFF623280), aonm = Color(0xFFEFE8F4), n4 = Color(0xFFE9DEEF), h1 = Color(0xFFE5D9EC), h2 = Color(0xFFC8AED7), h3 = Color(0xFFA075BB))
        "l-rose" -> UthoPalette(false, bg = Color(0xFFF6F5F1), surf = Color(0xFFFFFFFF), ink = Color(0xFF1B1B1F), muted = Color(0xFF5F5E66), body = Color(0xFF45444B), line = Color(0xFFE4E2DC), out = Color(0xFFC9C6BE), n2 = Color(0xFFECEAE4), n3 = Color(0xFFE1DED7), knob = Color(0xFF7A7880), muted2 = Color(0xFF8A8890), seccont = Color(0xFFFDF0E1), secborder = Color(0xFFF2D9BC), sectext = Color(0xFFA4520A), secfill = Color(0xFFA4520A), okcont = Color(0xFFE4F2E7), oktext = Color(0xFF1E6B34), afill = Color(0xFFB0275B), atext = Color(0xFFB0275B), acont = Color(0xFFF8ECF0), acont2 = Color(0xFFEFD4DE), adeep = Color(0xFF8D1F49), aonm = Color(0xFFF6E5EB), n4 = Color(0xFFF2DAE3), h1 = Color(0xFFEFD4DE), h2 = Color(0xFFDEA4BA), h3 = Color(0xFFC66389))
        "l-ocean" -> UthoPalette(false, bg = Color(0xFFF6F5F1), surf = Color(0xFFFFFFFF), ink = Color(0xFF1B1B1F), muted = Color(0xFF5F5E66), body = Color(0xFF45444B), line = Color(0xFFE4E2DC), out = Color(0xFFC9C6BE), n2 = Color(0xFFECEAE4), n3 = Color(0xFFE1DED7), knob = Color(0xFF7A7880), muted2 = Color(0xFF8A8890), seccont = Color(0xFFFDF0E1), secborder = Color(0xFFF2D9BC), sectext = Color(0xFFA4520A), secfill = Color(0xFFA4520A), okcont = Color(0xFFE4F2E7), oktext = Color(0xFF1E6B34), afill = Color(0xFF0B62A8), atext = Color(0xFF0B62A8), acont = Color(0xFFE9F1F7), acont2 = Color(0xFFCEE0EE), adeep = Color(0xFF094E86), aonm = Color(0xFFE2ECF5), n4 = Color(0xFFD6E4F0), h1 = Color(0xFFCEE0EE), h2 = Color(0xFF99BDDA), h3 = Color(0xFF4F8EC0))
        "d-indigo" -> UthoPalette(true, bg = Color(0xFF121316), surf = Color(0xFF1C1D22), ink = Color(0xFFE7E6EB), muted = Color(0xFFA9A7B1), body = Color(0xFFCDCBD3), line = Color(0xFF2E2F36), out = Color(0xFF4B4C55), n2 = Color(0xFF2A2B31), n3 = Color(0xFF34353C), knob = Color(0xFF8F8D98), muted2 = Color(0xFF8F8D98), seccont = Color(0xFF3A2915), secborder = Color(0xFF5C3F1F), sectext = Color(0xFFF2B26B), secfill = Color(0xFFA4520A), okcont = Color(0xFF1B3323), oktext = Color(0xFF85D49C), afill = Color(0xFF4757D8), atext = Color(0xFFAEB7FF), acont = Color(0xFF202548), acont2 = Color(0xFF2A326D), adeep = Color(0xFFAEB7FF), aonm = Color(0xFFE9EBFA), n4 = Color(0xFF2B3162), h1 = Color(0xFF292E59), h2 = Color(0xFF343D86), h3 = Color(0xFF3E4BB4))
        "d-teal" -> UthoPalette(true, bg = Color(0xFF121316), surf = Color(0xFF1C1D22), ink = Color(0xFFE7E6EB), muted = Color(0xFFA9A7B1), body = Color(0xFFCDCBD3), line = Color(0xFF2E2F36), out = Color(0xFF4B4C55), n2 = Color(0xFF2A2B31), n3 = Color(0xFF34353C), knob = Color(0xFF8F8D98), muted2 = Color(0xFF8F8D98), seccont = Color(0xFF3A2915), secborder = Color(0xFF5C3F1F), sectext = Color(0xFFF2B26B), secfill = Color(0xFFA4520A), okcont = Color(0xFF1B3323), oktext = Color(0xFF85D49C), afill = Color(0xFF00777A), atext = Color(0xFF7FD8D3), acont = Color(0xFF0D2D30), acont2 = Color(0xFF0A4043), adeep = Color(0xFF7FD8D3), aonm = Color(0xFFE0EFEF), n4 = Color(0xFF123C41), h1 = Color(0xFF14383C), h2 = Color(0xFF0D4E52), h3 = Color(0xFF066568))
        "d-plum" -> UthoPalette(true, bg = Color(0xFF121316), surf = Color(0xFF1C1D22), ink = Color(0xFFE7E6EB), muted = Color(0xFFA9A7B1), body = Color(0xFFCDCBD3), line = Color(0xFF2E2F36), out = Color(0xFF4B4C55), n2 = Color(0xFF2A2B31), n3 = Color(0xFF34353C), knob = Color(0xFF8F8D98), muted2 = Color(0xFF8F8D98), seccont = Color(0xFF3A2915), secborder = Color(0xFF5C3F1F), sectext = Color(0xFFF2B26B), secfill = Color(0xFFA4520A), okcont = Color(0xFF1B3323), oktext = Color(0xFF85D49C), afill = Color(0xFF8A4CB0), atext = Color(0xFFDDB8F5), acont = Color(0xFF31223E), acont2 = Color(0xFF482D5B), adeep = Color(0xFFDDB8F5), aonm = Color(0xFFF1EAF6), n4 = Color(0xFF422D54), h1 = Color(0xFF3D2B4D), h2 = Color(0xFF583770), h3 = Color(0xFF744394))
        "d-rose" -> UthoPalette(true, bg = Color(0xFF121316), surf = Color(0xFF1C1D22), ink = Color(0xFFE7E6EB), muted = Color(0xFFA9A7B1), body = Color(0xFFCDCBD3), line = Color(0xFF2E2F36), out = Color(0xFF4B4C55), n2 = Color(0xFF2A2B31), n3 = Color(0xFF34353C), knob = Color(0xFF8F8D98), muted2 = Color(0xFF8F8D98), seccont = Color(0xFF3A2915), secborder = Color(0xFF5C3F1F), sectext = Color(0xFFF2B26B), secfill = Color(0xFFA4520A), okcont = Color(0xFF1B3323), oktext = Color(0xFF85D49C), afill = Color(0xFFB92F63), atext = Color(0xFFFFB3CA), acont = Color(0xFF3D1A2A), acont2 = Color(0xFF5D2039), adeep = Color(0xFFFFB3CA), aonm = Color(0xFFF7E6EC), n4 = Color(0xFF532339), h1 = Color(0xFF4B2236), h2 = Color(0xFF722746), h3 = Color(0xFF9A2B56))
        "d-ocean" -> UthoPalette(true, bg = Color(0xFF121316), surf = Color(0xFF1C1D22), ink = Color(0xFFE7E6EB), muted = Color(0xFFA9A7B1), body = Color(0xFFCDCBD3), line = Color(0xFF2E2F36), out = Color(0xFF4B4C55), n2 = Color(0xFF2A2B31), n3 = Color(0xFF34353C), knob = Color(0xFF8F8D98), muted2 = Color(0xFF8F8D98), seccont = Color(0xFF3A2915), secborder = Color(0xFF5C3F1F), sectext = Color(0xFFF2B26B), secfill = Color(0xFFA4520A), okcont = Color(0xFF1B3323), oktext = Color(0xFF85D49C), afill = Color(0xFF1569B0), atext = Color(0xFF9DCBFF), acont = Color(0xFF13293E), acont2 = Color(0xFF133A5B), adeep = Color(0xFF9DCBFF), aonm = Color(0xFFE3EDF6), n4 = Color(0xFF1A3854), h1 = Color(0xFF1A344D), h2 = Color(0xFF184770), h3 = Color(0xFF165A94))
        else -> of(dark, "indigo")
    }
}
