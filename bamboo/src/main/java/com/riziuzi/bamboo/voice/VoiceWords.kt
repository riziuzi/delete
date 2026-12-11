package com.riziuzi.bamboo.voice

import android.content.Context

/**
 * Words the phone's recogniser should expect at a check-in (Android 13+ "biasing strings"): common study
 * subjects, so short answers like "Polity" or "Organic" are heard correctly.
 */
object VoiceWords {
    const val EXTRA_BIASING_STRINGS = "android.speech.extra.BIASING_STRINGS"

    private val COMMON = listOf(
        "Maths", "Physics", "Chemistry", "Biology", "Botany", "Zoology", "History", "Modern history",
        "Ancient history", "Medieval history", "Geography", "Polity", "Economics", "Economy", "Environment",
        "Ethics", "Essay", "English", "Hindi", "Science", "Computer science", "Coding", "Programming",
        "Reading", "Revision", "Current affairs", "Answer writing", "Optional", "Reasoning", "Aptitude",
        "Organic chemistry", "Inorganic chemistry", "Physical chemistry", "Calculus", "Algebra", "Statistics",
    )

    fun list(ctx: Context): ArrayList<String> = ArrayList(COMMON)
}
