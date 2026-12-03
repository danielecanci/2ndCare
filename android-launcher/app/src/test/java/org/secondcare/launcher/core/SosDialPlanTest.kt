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
    ) = DeviceCapabilities(
        hasTelephony = hasTelephony,
        hasSim = hasSim,
        canPlaceCalls = canPlaceCalls,
        hasDialer = hasDialer,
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
    fun `a device without sim falls back to the dialer`() {
        val plan = SosDialPlan.forContact(maria, capabilities(hasSim = false))

        assertTrue(plan is SosDialPlan.Dial)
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
}
