package org.secondcare.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.secondcare.launcher.domain.Contact

class SosDialPlanTest {

    private val maria = Contact(id = "a", name = " Maria ", phoneNumber = " +39 333 1234567 ")

    private fun capabilities(
        hasTelephony: Boolean = true,
        hasSim: Boolean = true,
        canPlaceCalls: Boolean = true,
        hasDialer: Boolean = true,
        hasNetwork: Boolean = false,
        hasWifiCallApp: Boolean = false,
    ) = DeviceCapabilities(
        hasTelephony = hasTelephony,
        hasSim = hasSim,
        canPlaceCalls = canPlaceCalls,
        hasDialer = hasDialer,
        hasNetwork = hasNetwork,
        hasWifiCallApp = hasWifiCallApp,
    )

    @Test
    fun `a phone with sim and permission places the call directly`() {
        val plan = SosDialPlan.forContact(maria, capabilities())

        assertTrue(plan is SosDialPlan.Call)
        assertEquals("Maria", plan?.contactName)
        assertEquals("+39 333 1234567", plan?.phoneNumber)
    }

    @Test
    fun `without the call permission the dialer opens instead`() {
        val plan = SosDialPlan.forContact(maria, capabilities(canPlaceCalls = false))

        assertTrue(plan is SosDialPlan.Dial)
    }

    @Test
    fun `without telephony the number is shown even if an app handles tel`() {
        // Fire OS 5: Skype si registra su tel: anche senza modulo telefonico. Non va aperto.
        val plan = SosDialPlan.forContact(maria, capabilities(hasTelephony = false))

        assertTrue(plan is SosDialPlan.ShowNumber)
    }

    @Test
    fun `a device without sim or wifi address shows the number`() {
        val plan = SosDialPlan.forContact(maria, capabilities(hasSim = false))

        assertTrue(plan is SosDialPlan.ShowNumber)
    }

    @Test
    fun `without telephony and without a dialer the number is shown`() {
        val plan = SosDialPlan.forContact(
            maria,
            capabilities(hasTelephony = false, hasDialer = false),
        )

        assertTrue(plan is SosDialPlan.ShowNumber)
        assertEquals("Maria", plan?.contactName)
        assertEquals("+39 333 1234567", plan?.phoneNumber)
    }

    @Test
    fun `without sim and without a dialer the number is shown`() {
        val plan = SosDialPlan.forContact(maria, capabilities(hasSim = false, hasDialer = false))

        assertTrue(plan is SosDialPlan.ShowNumber)
    }

    @Test
    fun `a contact tap never places a direct call`() {
        val plan = SosDialPlan.forContactTap(maria, capabilities())

        assertTrue(plan is SosDialPlan.Dial)
    }

    @Test
    fun `a contact tap without telephony shows the number`() {
        val plan = SosDialPlan.forContactTap(maria, capabilities(hasTelephony = false))

        assertTrue(plan is SosDialPlan.ShowNumber)
    }

    @Test
    fun `a contact tap without a dialer shows the number`() {
        val plan = SosDialPlan.forContactTap(maria, capabilities(hasDialer = false))

        assertTrue(plan is SosDialPlan.ShowNumber)
    }

    @Test
    fun `no contact means no plan`() {
        assertNull(SosDialPlan.forContact(null, capabilities()))
    }

    @Test
    fun `an incomplete contact is not callable`() {
        val incomplete = Contact(id = "a", name = "Maria", phoneNumber = " ")

        assertNull(SosDialPlan.forContact(incomplete, capabilities()))
    }

    @Test
    fun `wifi call starts for sos and contact tap without sim when ready`() {
        val contact = maria.copy(wifiCallUri = " sip:maria@example.org ")
        val device = capabilities(hasTelephony = false, hasSim = false, hasNetwork = true, hasWifiCallApp = true)

        assertEquals(
            SosDialPlan.WifiCall("Maria", "+39 333 1234567", "sip:maria@example.org"),
            SosDialPlan.forContact(contact, device),
        )
        assertEquals(SosDialPlan.forContact(contact, device), SosDialPlan.forContactTap(contact, device))
    }

    @Test
    fun `ready sim takes priority over wifi even without direct call permission`() {
        val contact = maria.copy(wifiCallUri = "sip:maria@example.org")
        val device = capabilities(hasNetwork = true, hasWifiCallApp = true)

        assertTrue(SosDialPlan.forContact(contact, device) is SosDialPlan.Call)
        assertTrue(SosDialPlan.forContactTap(contact, device) is SosDialPlan.Dial)
        assertTrue(SosDialPlan.forContact(contact, device.copy(canPlaceCalls = false)) is SosDialPlan.Dial)
        assertTrue(
            SosDialPlan.forContact(contact, device.copy(canPlaceCalls = false, hasDialer = false)) is
                SosDialPlan.ShowNumber,
        )
    }

    @Test
    fun `wifi unavailable or invalid always shows number`() {
        val contact = maria.copy(wifiCallUri = "sip:maria@example.org")
        val ready = capabilities(hasTelephony = false, hasSim = false, hasNetwork = true, hasWifiCallApp = true)
        val cases = listOf(
            contact to ready.copy(hasNetwork = false),
            contact to ready.copy(hasWifiCallApp = false),
            contact.copy(wifiCallUri = null) to ready,
            contact.copy(wifiCallUri = "https://example.org") to ready,
            contact.copy(wifiCallUri = "sip:user:password@example.org") to ready,
        )
        cases.forEach { (entry, device) ->
            assertTrue(SosDialPlan.forContact(entry, device) is SosDialPlan.ShowNumber)
            assertTrue(SosDialPlan.forContactTap(entry, device) is SosDialPlan.ShowNumber)
        }
    }

    @Test
    fun `phone without sim can use wifi`() {
        val contact = maria.copy(wifiCallUri = "sip:maria@example.org")
        val device = capabilities(hasSim = false, hasNetwork = true, hasWifiCallApp = true)
        assertTrue(SosDialPlan.forContact(contact, device) is SosDialPlan.WifiCall)
    }
}
