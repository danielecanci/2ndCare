package org.secondcare.launcher.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactTest {

    private fun contact(
        name: String = "Maria",
        phoneNumber: String = "+39 333 1234567",
    ) = Contact(id = "id-1", name = name, phoneNumber = phoneNumber)

    @Test
    fun `initial uppercases the first letter`() {
        assertEquals("M", contact(name = "maria").initial)
        assertEquals("M", contact(name = "  Maria  ").initial)
    }

    @Test
    fun `initial handles accented letters`() {
        assertEquals("È", contact(name = "èlia").initial)
    }

    @Test
    fun `initial keeps a whole emoji instead of half a surrogate pair`() {
        assertEquals("👵", contact(name = "👵 Maria").initial)
    }

    @Test
    fun `initial falls back to a question mark when the name is empty`() {
        assertEquals("?", contact(name = "").initial)
        assertEquals("?", contact(name = "   ").initial)
    }

    @Test
    fun `contact is complete only with id, name and phone number`() {
        assertTrue(contact().isComplete)
        assertFalse(contact(name = " ").isComplete)
        assertFalse(contact(phoneNumber = "").isComplete)
        assertFalse(Contact(id = "", name = "Maria", phoneNumber = "333").isComplete)
    }
}
