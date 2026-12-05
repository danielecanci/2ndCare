package org.secondcare.launcher.kiosk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HearingBoostControllerTest {

    private val controller = HearingBoostController()

    @Test
    fun `does not ring when the caregiver flag is off`() {
        assertEquals(
            HearingBoostAction.NONE,
            controller.onWindowState(enabled = false, className = CLASS_INCOMING, now = 1_000L),
        )
        assertFalse(controller.isRinging)
    }

    @Test
    fun `starts on the incoming call screen`() {
        assertEquals(
            HearingBoostAction.START,
            controller.onWindowState(enabled = true, className = CLASS_INCOMING, now = 1_000L),
        )
        assertTrue(controller.isRinging)
    }

    @Test
    fun `recognizes incoming variants by name`() {
        assertEquals(
            HearingBoostAction.START,
            controller.onWindowState(
                enabled = true,
                className = "org.linphone.call.CallIncomingVideoActivity",
                now = 1_000L,
            ),
        )
    }

    @Test
    fun `starts from a Linphone notification when not in a call`() {
        assertEquals(
            HearingBoostAction.START,
            controller.onNotification(enabled = true, now = 1_000L),
        )
        assertTrue(controller.isRinging)
    }

    @Test
    fun `ignores notifications when the flag is off`() {
        assertEquals(
            HearingBoostAction.NONE,
            controller.onNotification(enabled = false, now = 1_000L),
        )
        assertFalse(controller.isRinging)
    }

    @Test
    fun `a repeated notification does not restart the signal`() {
        controller.onNotification(enabled = true, now = 1_000L)

        assertEquals(
            HearingBoostAction.NONE,
            controller.onNotification(enabled = true, now = 1_200L),
        )
    }

    @Test
    fun `stops immediately when the call is answered`() {
        controller.onWindowState(enabled = true, className = CLASS_INCOMING, now = 1_000L)

        assertEquals(
            HearingBoostAction.STOP,
            controller.onWindowState(enabled = true, className = CLASS_CALL, now = 1_100L),
        )
        assertFalse(controller.isRinging)
        assertTrue(controller.isInCall)
    }

    @Test
    fun `stops immediately when the call ends on the dialer`() {
        controller.onWindowState(enabled = true, className = CLASS_INCOMING, now = 1_000L)

        assertEquals(
            HearingBoostAction.STOP,
            controller.onWindowState(enabled = true, className = CLASS_DIALER, now = 5_000L),
        )
        assertFalse(controller.isRinging)
        assertFalse(controller.isInCall)
    }

    @Test
    fun `stops on any non-call Linphone screen`() {
        controller.onWindowState(enabled = true, className = CLASS_INCOMING, now = 1_000L)

        assertEquals(
            HearingBoostAction.STOP,
            controller.onWindowState(enabled = true, className = CLASS_MAIN, now = 2_000L),
        )
        assertFalse(controller.isRinging)
    }

    @Test
    fun `ignores notifications while the active call screen is open`() {
        controller.onWindowState(enabled = true, className = CLASS_CALL, now = 1_000L)

        assertEquals(
            HearingBoostAction.NONE,
            controller.onNotification(enabled = true, now = 1_500L),
        )
        assertFalse(controller.isRinging)
    }

    @Test
    fun `keeps ringing before the safety timeout`() {
        controller.onWindowState(enabled = true, className = CLASS_INCOMING, now = 1_000L)

        assertEquals(
            HearingBoostAction.NONE,
            controller.onTimeout(1_000L + HearingBoostController.DEFAULT_SAFETY_TIMEOUT_MILLIS - 1),
        )
        assertTrue(controller.isRinging)
    }

    @Test
    fun `stops at the safety timeout`() {
        controller.onWindowState(enabled = true, className = CLASS_INCOMING, now = 1_000L)

        assertEquals(
            HearingBoostAction.STOP,
            controller.onTimeout(1_000L + HearingBoostController.DEFAULT_SAFETY_TIMEOUT_MILLIS),
        )
        assertFalse(controller.isRinging)
    }

    @Test
    fun `the timeout does nothing when the signal is not ringing`() {
        assertEquals(
            HearingBoostAction.NONE,
            controller.onTimeout(1_000_000L),
        )
    }

    @Test
    fun `can start again after the safety timeout`() {
        controller.onNotification(enabled = true, now = 1_000L)
        controller.onTimeout(1_000L + HearingBoostController.DEFAULT_SAFETY_TIMEOUT_MILLIS)

        assertEquals(
            HearingBoostAction.START,
            controller.onNotification(enabled = true, now = 50_000L),
        )
    }

    @Test
    fun `turning the flag off stops a running signal`() {
        controller.onNotification(enabled = true, now = 1_000L)

        assertEquals(
            HearingBoostAction.STOP,
            controller.onWindowState(enabled = false, className = CLASS_DIALER, now = 1_500L),
        )
        assertFalse(controller.isRinging)
    }

    @Test
    fun `reset stops a running signal`() {
        controller.onNotification(enabled = true, now = 1_000L)

        assertEquals(HearingBoostAction.STOP, controller.reset())
        assertFalse(controller.isRinging)
        assertFalse(controller.isInCall)
    }

    @Test
    fun `a missed-call notification after the call does not restart the signal`() {
        controller.onWindowState(enabled = true, className = CLASS_CALL, now = 1_000L)
        controller.onWindowState(enabled = true, className = CLASS_DIALER, now = 2_000L)

        assertEquals(
            HearingBoostAction.NONE,
            controller.onNotification(enabled = true, now = 2_500L),
        )
        assertFalse(controller.isRinging)
    }

    @Test
    fun `a missed-call notification right after the return home is still ignored`() {
        controller.onWindowState(enabled = true, className = CLASS_CALL, now = 1_000L)
        controller.onWindowState(enabled = true, className = CLASS_DIALER, now = 2_000L)
        controller.reset()

        assertEquals(
            HearingBoostAction.NONE,
            controller.onNotification(enabled = true, now = 2_400L),
        )
        assertFalse(controller.isRinging)
    }

    @Test
    fun `a new notification is accepted once the cooldown has expired`() {
        controller.onWindowState(enabled = true, className = CLASS_CALL, now = 1_000L)
        controller.onWindowState(enabled = true, className = CLASS_DIALER, now = 2_000L)

        assertEquals(
            HearingBoostAction.START,
            controller.onNotification(
                enabled = true,
                now = 2_000L + HearingBoostController.NOTIFICATION_COOLDOWN_MILLIS,
            ),
        )
    }

    @Test
    fun `ignores other packages`() {
        assertEquals(
            HearingBoostAction.NONE,
            controller.onWindowState(enabled = true, className = "com.android.settings.Settings", now = 1_000L),
        )
        assertFalse(controller.isRinging)
    }

    @Test
    fun `an outgoing call screen is not an incoming ring`() {
        assertEquals(
            HearingBoostAction.NONE,
            controller.onWindowState(enabled = true, className = CLASS_OUTGOING, now = 1_000L),
        )
        assertFalse(controller.isRinging)
        assertTrue(controller.isInCall)
    }

    private companion object {
        const val CLASS_INCOMING = "org.linphone.call.CallIncomingActivity"
        const val CLASS_CALL = "org.linphone.call.CallActivity"
        const val CLASS_OUTGOING = "org.linphone.call.CallOutgoingActivity"
        const val CLASS_DIALER = "org.linphone.dialer.DialerActivity"
        const val CLASS_MAIN = "org.linphone.LinphoneActivity"
    }
}
