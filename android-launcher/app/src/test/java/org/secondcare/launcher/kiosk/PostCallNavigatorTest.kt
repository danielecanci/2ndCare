package org.secondcare.launcher.kiosk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostCallNavigatorTest {

    private val navigator = PostCallNavigator()

    @Test
    fun `does nothing before any Linphone call`() {
        assertEquals(
            PostCallDecision.None,
            navigator.onWindowState(CLASS_DIALER, paused = false, now = 1_000L),
        )
        assertFalse(navigator.onTimer(2_000L))
    }

    @Test
    fun `marks an incoming call as in call`() {
        assertEquals(
            PostCallDecision.InCall,
            navigator.onWindowState(CLASS_INCOMING, paused = false, now = 1_000L),
        )
        assertTrue(navigator.isInCall)
        assertFalse(navigator.onTimer(1_500L))
    }

    @Test
    fun `does not return between incoming and active call`() {
        navigator.onWindowState(CLASS_INCOMING, paused = false, now = 1_000L)
        assertEquals(
            PostCallDecision.InCall,
            navigator.onWindowState(CLASS_CALL, paused = false, now = 1_050L),
        )
        assertTrue(navigator.isInCall)
        assertFalse(navigator.onTimer(1_400L))
    }

    @Test
    fun `schedules the return when the dialer replaces the call`() {
        navigator.onWindowState(CLASS_CALL, paused = false, now = 1_000L)

        assertEquals(
            PostCallDecision.ReturnHomeAfter(PostCallNavigator.DEFAULT_DEBOUNCE_MILLIS),
            navigator.onWindowState(CLASS_DIALER, paused = false, now = 5_000L),
        )
        assertFalse(navigator.isInCall)
        assertFalse(navigator.onTimer(5_299L))
        assertTrue(navigator.onTimer(5_300L))
    }

    @Test
    fun `treats any non-call Linphone screen as the end of the call`() {
        navigator.onWindowState(CLASS_CALL, paused = false, now = 1_000L)

        assertEquals(
            PostCallDecision.ReturnHomeAfter(PostCallNavigator.DEFAULT_DEBOUNCE_MILLIS),
            navigator.onWindowState(CLASS_MAIN, paused = false, now = 2_000L),
        )
        assertTrue(navigator.onTimer(2_300L))
    }

    @Test
    fun `does not hijack the tablet when the dialer was opened without a call`() {
        assertEquals(
            PostCallDecision.None,
            navigator.onWindowState(CLASS_DIALER, paused = false, now = 1_000L),
        )
        assertFalse(navigator.onTimer(2_000L))
    }

    @Test
    fun `cancels the return if a call screen reappears during the debounce`() {
        navigator.onWindowState(CLASS_CALL, paused = false, now = 1_000L)
        navigator.onWindowState(CLASS_DIALER, paused = false, now = 2_000L)

        assertEquals(
            PostCallDecision.InCall,
            navigator.onWindowState(CLASS_INCOMING, paused = false, now = 2_100L),
        )
        assertTrue(navigator.isInCall)
        assertFalse(navigator.onTimer(2_300L))
    }

    @Test
    fun `a second non-call screen does not move the deadline`() {
        navigator.onWindowState(CLASS_CALL, paused = false, now = 1_000L)
        navigator.onWindowState(CLASS_DIALER, paused = false, now = 2_000L)

        assertEquals(
            PostCallDecision.None,
            navigator.onWindowState(CLASS_DIALER, paused = false, now = 2_100L),
        )
        assertFalse(navigator.onTimer(2_299L))
        assertTrue(navigator.onTimer(2_300L))
    }

    @Test
    fun `never returns while the caregiver pause is active`() {
        navigator.onWindowState(CLASS_CALL, paused = false, now = 1_000L)

        assertEquals(
            PostCallDecision.None,
            navigator.onWindowState(CLASS_DIALER, paused = true, now = 2_000L),
        )
        assertFalse(navigator.isInCall)
        assertFalse(navigator.onTimer(2_300L))
    }

    @Test
    fun `a pause clears a return already scheduled`() {
        navigator.onWindowState(CLASS_CALL, paused = false, now = 1_000L)
        navigator.onWindowState(CLASS_DIALER, paused = false, now = 2_000L)

        navigator.onWindowState(CLASS_DIALER, paused = true, now = 2_100L)

        assertFalse(navigator.onTimer(2_300L))
    }

    @Test
    fun `keeps tracking a call started during a pause and returns once it expires`() {
        assertEquals(
            PostCallDecision.InCall,
            navigator.onWindowState(CLASS_CALL, paused = true, now = 1_000L),
        )

        assertEquals(
            PostCallDecision.ReturnHomeAfter(PostCallNavigator.DEFAULT_DEBOUNCE_MILLIS),
            navigator.onWindowState(CLASS_DIALER, paused = false, now = 2_000L),
        )
        assertTrue(navigator.onTimer(2_300L))
    }

    @Test
    fun `ignores other packages`() {
        navigator.onWindowState(CLASS_CALL, paused = false, now = 1_000L)

        assertEquals(
            PostCallDecision.None,
            navigator.onWindowState("com.android.settings.Settings", paused = false, now = 2_000L),
        )
        assertTrue(navigator.isInCall)
    }

    @Test
    fun `ignores a missing class name`() {
        navigator.onWindowState(CLASS_CALL, paused = false, now = 1_000L)

        assertEquals(
            PostCallDecision.None,
            navigator.onWindowState(null, paused = false, now = 2_000L),
        )
        assertTrue(navigator.isInCall)
    }

    @Test
    fun `an outgoing call counts as a call screen`() {
        assertEquals(
            PostCallDecision.InCall,
            navigator.onWindowState(CLASS_OUTGOING, paused = false, now = 1_000L),
        )
        assertTrue(navigator.isInCall)
    }

    @Test
    fun `reset clears both the call and the pending return`() {
        navigator.onWindowState(CLASS_CALL, paused = false, now = 1_000L)
        navigator.onWindowState(CLASS_DIALER, paused = false, now = 2_000L)

        navigator.reset()

        assertFalse(navigator.isInCall)
        assertFalse(navigator.onTimer(2_300L))
    }

    private companion object {
        const val CLASS_INCOMING = "org.linphone.call.CallIncomingActivity"
        const val CLASS_CALL = "org.linphone.call.CallActivity"
        const val CLASS_OUTGOING = "org.linphone.call.CallOutgoingActivity"
        const val CLASS_DIALER = "org.linphone.dialer.DialerActivity"
        const val CLASS_MAIN = "org.linphone.LinphoneActivity"
    }
}
