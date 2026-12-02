package org.secondcare.launcher.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EmergencyContactsTest {

    private val maria = Contact(id = "a", name = "Maria", phoneNumber = "333")
    private val giuseppe = Contact(id = "b", name = "Giuseppe", phoneNumber = "444")
    private val anna = Contact(id = "c", name = "Anna", phoneNumber = "555")
    private val incomplete = Contact(id = "d", name = "Pietro", phoneNumber = " ")

    private val contacts = listOf(maria, giuseppe, anna, incomplete)

    @Test
    fun `preferred contacts win and keep the caregiver order`() {
        assertEquals(giuseppe, EmergencyContacts.resolve(contacts, listOf("b", "a")))
    }

    @Test
    fun `a missing preferred contact is skipped`() {
        assertEquals(anna, EmergencyContacts.resolve(contacts, listOf("missing", "c")))
    }

    @Test
    fun `an incomplete preferred contact is skipped`() {
        assertEquals(maria, EmergencyContacts.resolve(contacts, listOf("d")))
    }

    @Test
    fun `without preferences the first complete contact is used`() {
        assertEquals(maria, EmergencyContacts.resolve(contacts, emptyList()))
    }

    @Test
    fun `no complete contact means no emergency call`() {
        assertNull(EmergencyContacts.resolve(listOf(incomplete), emptyList()))
        assertNull(EmergencyContacts.resolve(emptyList(), listOf("a")))
    }

    @Test
    fun `ordered puts the preferred contacts first and the rest after`() {
        assertEquals(
            listOf(anna, maria, giuseppe),
            EmergencyContacts.ordered(contacts, listOf("c")),
        )
    }

    @Test
    fun `duplicate and unknown ids do not duplicate contacts`() {
        assertEquals(
            listOf(giuseppe, maria, anna),
            EmergencyContacts.ordered(contacts, listOf("b", "b", "unknown")),
        )
    }
}
