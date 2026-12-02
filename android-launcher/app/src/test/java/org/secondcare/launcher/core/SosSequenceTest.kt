package org.secondcare.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SosSequenceTest {

    private fun sequence(requiresHold: Boolean = true) = SosSequence(requiresHold = requiresHold)

    @Test
    fun `holding for two seconds starts the countdown`() {
        val sos = sequence()

        assertEquals(SosState.Holding(0), sos.press(0))
        assertEquals(SosState.Holding(0), sos.tick(1_999))
        assertEquals(SosState.Counting(2_000, 5_000), sos.tick(2_000))
    }

    @Test
    fun `releasing before two seconds cancels the hold`() {
        val sos = sequence()

        sos.press(0)

        assertEquals(SosState.Idle, sos.release(1_999))
    }

    @Test
    fun `releasing just after the hold threshold starts the countdown`() {
        val sos = sequence()

        sos.press(0)

        // Nessun tick tra i 2 s e il rilascio: il tempo trascorso vale comunque.
        assertEquals(SosState.Counting(2_000, 5_000), sos.release(2_050))
    }

    @Test
    fun `releasing during the countdown does not cancel it`() {
        val sos = sequence()

        sos.press(0)
        sos.tick(2_000)

        assertEquals(SosState.Counting(2_000, 5_000), sos.release(2_500))
        assertEquals(SosState.Triggered(5_000), sos.tick(5_000))
    }

    @Test
    fun `the countdown triggers exactly at the deadline`() {
        val sos = sequence()

        sos.press(0)
        sos.tick(2_000)

        assertEquals(SosState.Counting(2_000, 5_000), sos.tick(4_999))
        assertEquals(SosState.Triggered(5_000), sos.tick(5_000))
    }

    @Test
    fun `cancel stops the countdown at the last instant`() {
        val sos = sequence()

        sos.press(0)
        sos.tick(2_000)
        assertEquals(SosState.Counting(2_000, 5_000), sos.tick(4_999))

        assertEquals(SosState.Idle, sos.cancel())
        assertEquals(SosState.Idle, sos.tick(10_000))
    }

    @Test
    fun `a late tick does not steal time from the countdown`() {
        val sos = sequence()

        sos.press(0)

        // La UI si è bloccata per un secondo: il countdown deve essere già a metà.
        assertEquals(SosState.Counting(2_000, 5_000), sos.tick(3_000))
        assertEquals(SosState.Triggered(5_000), sos.tick(5_000))
    }

    @Test
    fun `a very late tick triggers immediately`() {
        val sos = sequence()

        sos.press(0)

        assertEquals(SosState.Triggered(10_000), sos.tick(10_000))
    }

    @Test
    fun `with talkback a single press starts the countdown`() {
        val sos = sequence(requiresHold = false)

        assertEquals(SosState.Counting(100, 3_100), sos.press(100))
        assertEquals(SosState.Triggered(3_100), sos.tick(3_100))
    }

    @Test
    fun `a second press during the sequence is ignored`() {
        val sos = sequence()

        sos.press(0)
        assertEquals(SosState.Holding(0), sos.press(500))

        sos.tick(2_000)
        assertEquals(SosState.Counting(2_000, 5_000), sos.press(2_500))
    }

    @Test
    fun `reset returns to idle after a trigger`() {
        val sos = sequence(requiresHold = false)

        sos.press(0)
        sos.tick(3_000)
        assertTrue(sos.state is SosState.Triggered)

        sos.reset()

        assertEquals(SosState.Idle, sos.state)
        assertEquals(SosState.Counting(10_000, 13_000), sos.press(10_000))
    }

    @Test
    fun `remaining seconds count down from three`() {
        val sos = sequence()

        sos.press(0)
        sos.tick(2_000)

        assertEquals(3, sos.remainingSeconds(2_000))
        assertEquals(3, sos.remainingSeconds(2_001))
        assertEquals(2, sos.remainingSeconds(3_000))
        assertEquals(1, sos.remainingSeconds(4_000))
        assertEquals(1, sos.remainingSeconds(4_999))
        assertEquals(0, sos.remainingSeconds(5_000))
    }

    @Test
    fun `remaining seconds is zero outside the countdown`() {
        val sos = sequence()

        assertEquals(0, sos.remainingSeconds(0))

        sos.press(0)

        assertEquals(0, sos.remainingSeconds(0))
    }
}
