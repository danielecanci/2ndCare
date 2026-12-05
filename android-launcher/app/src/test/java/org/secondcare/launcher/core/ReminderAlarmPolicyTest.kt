package org.secondcare.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderAlarmPolicyTest {

    @Test
    fun `snooze attempts grow until the limit`() {
        assertEquals(1, ReminderAlarmPolicy.nextSnoozeAttempt(0))
        assertEquals(2, ReminderAlarmPolicy.nextSnoozeAttempt(1))
        assertEquals(3, ReminderAlarmPolicy.nextSnoozeAttempt(2))
    }

    @Test
    fun `after three automatic repetitions the alarm stops`() {
        assertNull(ReminderAlarmPolicy.nextSnoozeAttempt(3))
        assertNull(ReminderAlarmPolicy.nextSnoozeAttempt(99))
    }

    @Test
    fun `timeout is two minutes and snooze is five`() {
        assertEquals(120_000L, ReminderAlarmPolicy.TIMEOUT_MILLIS)
        assertEquals(300_000L, ReminderAlarmPolicy.SNOOZE_DELAY_MILLIS)
        assertEquals(3, ReminderAlarmPolicy.MAX_AUTO_SNOOZES)
    }
}
