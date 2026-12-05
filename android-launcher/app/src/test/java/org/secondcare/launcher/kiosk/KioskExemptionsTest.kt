package org.secondcare.launcher.kiosk

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KioskExemptionsTest {

    @Test
    fun `reminder alarm screen is exempt from the kiosk`() {
        assertTrue(KioskExemptions.isExempt(KioskExemptions.REMINDER_ALARM_ACTIVITY))
        assertTrue(KioskExemptions.isExempt("org.secondcare.launcher.ui.ReminderAlarmActivity"))
    }

    @Test
    fun `home and unknown screens are not exempt`() {
        assertFalse(KioskExemptions.isExempt("org.secondcare.launcher.ui.HomeActivity"))
        assertFalse(KioskExemptions.isExempt("org.secondcare.launcher.ui.CaregiverActivity"))
        assertFalse(KioskExemptions.isExempt(null))
    }
}
