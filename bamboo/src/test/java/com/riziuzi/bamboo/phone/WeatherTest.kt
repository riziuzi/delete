package com.riziuzi.bamboo.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeatherTest {
    @Test fun `a storm is only rain`() = assertEquals(listOf("rain", "rain", "rain"), listOf(61, 81, 99).map { Weather.kind(it, 80.0) })

    @Test fun `snow, fog, wind, sun, and nothing for a grey sky`() {
        assertEquals("snow", Weather.kind(73, 5.0)); assertEquals("fog", Weather.kind(45, 5.0)); assertEquals("wind", Weather.kind(3, 34.0)); assertEquals("sun", Weather.kind(0, 4.0))
        assertNull(Weather.kind(3, 4.0))
    }

    @Test fun `the place is only a region`() = assertEquals(listOf("25.4", "-0.1", "81.8"), listOf(25.4358, -0.1278, 81.8463).map(Weather::rough))
}
