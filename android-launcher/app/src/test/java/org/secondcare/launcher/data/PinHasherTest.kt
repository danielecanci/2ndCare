package org.secondcare.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    private fun pin(value: String) = value.toCharArray()

    @Test
    fun `the same pin verifies`() {
        val credential = PinHasher.create(pin("1234"))

        assertTrue(PinHasher.verify(pin("1234"), credential))
    }

    @Test
    fun `a different pin does not verify`() {
        val credential = PinHasher.create(pin("1234"))

        assertFalse(PinHasher.verify(pin("1235"), credential))
        assertFalse(PinHasher.verify(pin("123"), credential))
        assertFalse(PinHasher.verify(pin("12345"), credential))
    }

    @Test
    fun `salt is random, so equal pins produce different hashes`() {
        val first = PinHasher.create(pin("1234"))
        val second = PinHasher.create(pin("1234"))

        assertNotEquals(first.saltHex, second.saltHex)
        assertNotEquals(first.hashHex, second.hashHex)
    }

    @Test
    fun `credential contains hex of the expected length, never the pin`() {
        val credential = PinHasher.create(pin("4321"))

        assertEquals(32, credential.saltHex.length)
        assertEquals(64, credential.hashHex.length)
        assertNotEquals("4321", credential.hashHex)
        assertTrue(credential.hashHex.all { it in "0123456789abcdef" })
    }

    @Test
    fun `malformed hex is rejected instead of throwing`() {
        val valid = PinHasher.create(pin("1234"))

        assertFalse(PinHasher.verify(pin("1234"), valid.copy(saltHex = "zz")))
        assertFalse(PinHasher.verify(pin("1234"), valid.copy(hashHex = "abc")))
        assertFalse(PinHasher.verify(pin("1234"), valid.copy(hashHex = "")))
    }
}
