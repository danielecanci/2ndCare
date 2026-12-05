package org.secondcare.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HearingBoostPreferenceTest {

    private val storage = InMemoryStorage()
    private val preference = HearingBoostPreference(storage)

    @Test
    fun `is off by default`() {
        assertFalse(preference.enabled)
    }

    @Test
    fun `saves the flag immediately`() {
        preference.enabled = true

        assertTrue(storage.values[HearingBoostPreference.KEY] == true)
        assertTrue(preference.enabled)
    }

    @Test
    fun `can be turned off again`() {
        preference.enabled = true
        preference.enabled = false

        assertFalse(preference.enabled)
        assertEquals(false, storage.values[HearingBoostPreference.KEY])
    }

    @Test
    fun `a new instance reads the persisted value`() {
        preference.enabled = true

        val reopened = HearingBoostPreference(storage)

        assertTrue(reopened.enabled)
    }

    @Test
    fun `a missing key falls back to the default`() {
        storage.values.clear()

        assertFalse(preference.enabled)
    }

    private class InMemoryStorage : HearingBoostPreference.Storage {
        val values = mutableMapOf<String, Boolean>()

        override fun readBoolean(key: String, defaultValue: Boolean): Boolean =
            values[key] ?: defaultValue

        override fun writeBoolean(key: String, value: Boolean) {
            values[key] = value
        }
    }
}
