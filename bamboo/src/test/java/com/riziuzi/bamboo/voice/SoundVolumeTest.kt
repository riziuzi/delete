package com.riziuzi.bamboo.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Which volume of the phone each sound follows. The alarm, the start of a block and the microphone follow the alarm volume;
 * everything else in the app follows the media volume. Nothing follows the volume of the ringtone.
 */
class SoundVolumeTest {
    private val root = File("src/main/java/com/riziuzi/bamboo")
    private fun used(): Map<String, Set<String>> = root.walk().filter { it.extension == "kt" }.associate { f ->
        f.relativeTo(root).invariantSeparatorsPath to Regex("AudioAttributes\\.(USAGE_[A-Z_]+)").findAll(f.readText()).map { it.groupValues[1] }.toSortedSet()
    }.filterValues { it.isNotEmpty() }

    @Test fun every_sound_follows_the_volume_it_belongs_to() {
        val want = mapOf(
            "sleep/Sounds.kt" to setOf("USAGE_ALARM"), "morning/SoftMusic.kt" to setOf("USAGE_ALARM"), "ui/PushupGateActivity.kt" to setOf("USAGE_ALARM"),
            "voice/Earcons.kt" to setOf("USAGE_ALARM"), "ui/Calm.kt" to setOf("USAGE_ALARM", "USAGE_MEDIA"),
            "web/Sfx.kt" to setOf("USAGE_MEDIA"), "ui/home/Ambience.kt" to setOf("USAGE_MEDIA"), "sleep/AlarmSounds.kt" to setOf("USAGE_MEDIA"),
            "voice/Asker.kt" to setOf("USAGE_ASSISTANT"), "notify/Notes.kt" to setOf("USAGE_NOTIFICATION"),
        )
        assertEquals(want.toSortedMap(), used().toSortedMap())
    }

    @Test fun the_start_of_a_block_follows_the_alarm_volume_and_the_other_small_sounds_media() {
        val t = File(root, "ui/Calm.kt").readText()
        assertTrue(Regex("fun start\\(ctx: Context\\) = .*USAGE_ALARM").containsMatchIn(t))
        assertTrue(Regex("fun cancel\\(ctx: Context\\) = .*USAGE_MEDIA").containsMatchIn(t))
    }

    @Test fun the_volume_buttons_change_media_while_bamboo_is_open() =
        assertTrue("volumeControlStream = android.media.AudioManager.STREAM_MUSIC" in File(root, "ui/MainActivity.kt").readText())
}
