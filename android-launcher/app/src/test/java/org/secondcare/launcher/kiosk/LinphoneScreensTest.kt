package org.secondcare.launcher.kiosk

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinphoneScreensTest {

    @Test
    fun `recognizes the call activities seen on the Fire 7`() {
        assertTrue(LinphoneScreens.isCallScreen("org.linphone.call.CallActivity"))
        assertTrue(LinphoneScreens.isCallScreen("org.linphone.call.CallIncomingActivity"))
        assertTrue(LinphoneScreens.isCallScreen("org.linphone.call.CallOutgoingActivity"))
    }

    @Test
    fun `distinguishes incoming from an active call`() {
        assertTrue(LinphoneScreens.isIncomingScreen("org.linphone.call.CallIncomingActivity"))
        assertTrue(LinphoneScreens.isIncomingScreen("org.linphone.call.CallIncomingVideoActivity"))
        assertFalse(LinphoneScreens.isIncomingScreen("org.linphone.call.CallActivity"))
        assertTrue(LinphoneScreens.isActiveCallScreen("org.linphone.call.CallActivity"))
    }

    @Test
    fun `recognizes the dialer as a non-call screen`() {
        assertTrue(LinphoneScreens.isDialerScreen("org.linphone.dialer.DialerActivity"))
        assertTrue(LinphoneScreens.isNonCallScreen("org.linphone.dialer.DialerActivity"))
        assertFalse(LinphoneScreens.isCallScreen("org.linphone.dialer.DialerActivity"))
    }

    @Test
    fun `any other Linphone activity is a non-call screen`() {
        assertTrue(LinphoneScreens.isNonCallScreen("org.linphone.LinphoneActivity"))
    }

    @Test
    fun `ignores other packages and missing names`() {
        assertFalse(LinphoneScreens.isLinphone("com.android.settings.Settings"))
        assertFalse(LinphoneScreens.isLinphone(null))
        assertFalse(LinphoneScreens.isCallScreen(null))
    }
}
