package com.riziuzi.bamboo.pose

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Round 16 (your note: the photos were really bad; pick the best face, "a bit charming"). The morning photo is the
 * face with open eyes, a smile, looking at the phone, still and lit, not just the first face the camera sees.
 */
class ShotTest {
    private val w = 480f
    private val h = 640f

    private fun face(
        smile: Float? = 0.8f, eyes: Float? = 0.9f, yaw: Float = 2f, pitch: Float = 3f, roll: Float = 1f,
        faceW: Float = 180f, cx: Float = 240f, cy: Float = 270f, move: Float = 2f, light: Int = 130,
    ) = Shot.face(smile, eyes, eyes, yaw, pitch, roll, faceW, cx, cy, w, h, move, light)

    @Test fun aSmilingOpenEyedFaceLookingAtThePhoneBeatsTheFirstFaceSeen() {
        val best = face()
        // The first face: mid push-up, looking down at the floor, moving, small and off to one side.
        val first = face(smile = 0.05f, eyes = 0.6f, pitch = 22f, faceW = 70f, cx = 90f, cy = 480f, move = 30f)
        assertTrue("$best > $first", best > first + 0.35f)
        assertTrue(best > 0.85f)
    }

    @Test fun closedEyesNeverWin() {
        val blink = face(eyes = 0.1f)
        val plain = face(smile = 0.1f, yaw = 12f)
        assertTrue("$plain > $blink", plain > blink)
    }

    @Test fun aSmileBeatsTheSameFaceWithout() {
        assertTrue(face(smile = 0.9f) > face(smile = 0.1f) + 0.15f)
    }

    @Test fun turnedAwayOrBlurredLoses() {
        assertTrue(face() > face(yaw = 35f) + 0.15f)
        assertTrue(face() > face(move = 60f))
    }

    @Test fun tooDarkLosesToTheSameFaceLit() {
        assertTrue(face(light = 120) > face(light = 20))
    }
}
