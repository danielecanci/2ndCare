package org.secondcare.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TapCounterTest {

    @Test
    fun `four taps are not enough`() {
        val counter = TapCounter(requiredTaps = 5, windowMillis = 2_000)

        assertFalse(counter.register(0))
        assertFalse(counter.register(100))
        assertFalse(counter.register(200))
        assertFalse(counter.register(300))
    }

    @Test
    fun `the fifth tap within the window opens the door`() {
        val counter = TapCounter(requiredTaps = 5, windowMillis = 2_000)

        (0 until 4).forEach { assertFalse(counter.register(it * 100L)) }
        assertTrue(counter.register(400))
    }

    @Test
    fun `a pause longer than the window restarts the sequence`() {
        val counter = TapCounter(requiredTaps = 5, windowMillis = 1_000)

        (0 until 4).forEach { assertFalse(counter.register(it * 100L)) }
        // Tap troppo tardi: ricomincia da uno, non completa la sequenza.
        assertFalse(counter.register(3_000))
        assertFalse(counter.register(3_100))
        assertFalse(counter.register(3_200))
        assertFalse(counter.register(3_300))
        assertTrue(counter.register(3_400))
    }

    @Test
    fun `after a success the counter starts over`() {
        val counter = TapCounter(requiredTaps = 2, windowMillis = 1_000)

        assertFalse(counter.register(0))
        assertTrue(counter.register(100))

        assertFalse(counter.register(600))
        assertTrue(counter.register(700))
    }

    @Test
    fun `a single required tap triggers immediately`() {
        assertTrue(TapCounter(requiredTaps = 1).register(0))
    }
}
