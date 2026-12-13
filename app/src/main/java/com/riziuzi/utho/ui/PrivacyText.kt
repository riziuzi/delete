package com.riziuzi.utho.ui

// Generated from the same text as PRIVACY.md (the public privacy policy link for Google Play). Keep them the same.
object PrivacyText {
    const val EFFECTIVE = "5 December 2026"
    const val URL = "https://github.com/riziuzi/delete/blob/pushup-alarm/PRIVACY.md"
    val sections: List<Pair<String, List<String>>> = listOf(
        "Who this covers" to listOf(
            "Utho is a wake-up and study app for exam aspirants. This policy explains what Utho uses on your phone, what it keeps, and what it never does.",
        ),
        "No account, no ads, nothing uploaded" to listOf(
            "Utho has no sign-in and shows no ads.",
            "Everything Utho keeps stays on your phone. Utho does not upload your study record, notes, photos or voice anywhere, and does not sell or share your data with anyone.",
            "Utho uses Google's ML Kit, on the phone, to count push-up reps and to see whether someone is at the desk. Images are processed on the phone and never sent. ML Kit may send Google basic device information and performance figures (such as the phone model and how fast it ran) and download model updates; see Google's ML Kit terms.",
        ),
        "What Utho keeps on your phone" to listOf(
            "What you enter: your name, exam, exam date, subjects, daily study goal and alarm settings.",
            "Your study record: study sessions (start, end, subject), your check-in answers as text, journal notes and mood, workouts (exercise, count, time), desk check results (time and \"at the desk: yes or no\"), and the names of other apps opened during study time with their minutes.",
        ),
        "Camera" to listOf(
            "Push-up alarm: the camera counts your reps live on the phone. Camera frames are not saved.",
            "Desk check (off unless you turn it on): while you study with the phone on a stand, Utho uses the front camera 3 to 4 times an hour, also with the screen off and the phone locked. A notice shows 5 seconds before each photo. Each photo is checked on the phone for a person at the desk and thrown away at once. Photos are never saved or sent. You can stop it any time from the timer notification.",
            "Lab, screen-off photo test (a test you start yourself in More options > Lab): keeps that one photo on your phone so you can see it, until you delete it.",
        ),
        "Microphone" to listOf(
            "Voice check-ins and spoken notes: after asking \"Kya padha?\", Utho listens for a few seconds.",
            "Your speech is turned into text by your phone's speech recognition service, on the phone when it can. If your phone can only do this online, that service (for example Google's) handles the audio under its own privacy policy. Utho keeps only the text. Sound is never saved.",
        ),
        "App use (Usage access, optional)" to listOf(
            "If you allow Usage access, Utho reads which app was open and for how long, only during your study time, so that time in other apps isn't counted as study. Only the app's name and the minutes are kept. You can turn this off in Android's settings any time.",
        ),
        "Motion sensor" to listOf(
            "Utho reads the motion sensor for about 1.5 seconds when a study block starts and a few minutes into study, to tell whether the phone is lying still or face down. Only the result is used; nothing else is kept.",
        ),
        "Notifications, alarms and pop-ups" to listOf(
            "Used for the morning alarm, check-ins, the study timer, the night check and reminders.",
        ),
        "Backups" to listOf(
            "\"Back up to a file\" saves a copy of your record wherever you choose; \"Restore from a backup file\" reads it back. You decide where that file goes.",
            "If backup is on in your phone's settings, Android may include Utho's data in your phone's own backup to your Google account.",
        ),
        "Deleting your data" to listOf(
            "More options > Delete all my data removes everything Utho keeps. Uninstalling Utho also removes it.",
        ),
        "Children" to listOf(
            "Utho is made for exam aspirants and is not directed at children under 13.",
        ),
        "Changes and contact" to listOf(
            "If this policy changes, the new version will be posted at the same address with a new date.",
            "Questions: open an issue at https://github.com/riziuzi/delete/issues",
        ),
    )
}
