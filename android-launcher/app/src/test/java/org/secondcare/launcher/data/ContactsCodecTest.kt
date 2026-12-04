package org.secondcare.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.secondcare.launcher.core.Result
import org.secondcare.launcher.domain.Contact

class ContactsCodecTest {

    private val maria = Contact(id = "a", name = "Maria", phoneNumber = "+39 333 1234567")
    private val giuseppe = Contact(
        id = "b",
        name = "Giuseppe",
        phoneNumber = "055 123456",
        photoPath = "b.jpg",
    )

    @Test
    fun `encode and decode keep every field`() {
        val contacts = listOf(maria.copy(wifiCallUri = "sip:maria@example.org"), giuseppe)
        val decoded = ContactsCodec.decode(ContactsCodec.encode(contacts))
        assertEquals(contacts, decoded)
    }

    @Test
    fun `legacy contact without wifi field remains readable`() {
        val raw = """{"version":1,"contacts":[{"id":"a","name":"Maria","phoneNumber":"333"}]}"""
        assertEquals(Contact(id = "a", name = "Maria", phoneNumber = "333"), ContactsCodec.decode(raw).single())
    }

    @Test
    fun `encoded file always carries the schema version`() {
        val raw = ContactsCodec.encode(listOf(maria))
        assertTrue("manca version: $raw", raw.contains("\"version\":1"))
    }

    @Test
    fun `accents, apostrophes and quotes survive a round trip`() {
        val tricky = Contact(
            id = "c",
            name = "Niccolò D'Angelo \"Nico\"",
            phoneNumber = "+39 055 123-4567",
        )
        assertEquals(listOf(tricky), ContactsCodec.decode(ContactsCodec.encode(listOf(tricky))))
    }

    @Test
    fun `fields added by a future version are ignored`() {
        val raw = """
            {"version":1,"contacts":[
              {"id":"a","name":"Maria","phoneNumber":"333","futureField":true}
            ]}
        """.trimIndent()
        assertEquals(listOf("Maria"), ContactsCodec.decode(raw).map { it.name })
    }

    @Test
    fun `a file from a newer app version is rejected instead of guessed`() {
        val error = assertThrows(ContactDataException::class.java) {
            ContactsCodec.decode("""{"version":2,"contacts":[]}""")
        }
        assertEquals(Result.Reason.UNSUPPORTED_VERSION, error.reason)
    }

    @Test
    fun `truncated json is corrupted`() {
        val error = assertThrows(ContactDataException::class.java) {
            ContactsCodec.decode("""{"version":1,"contacts":[{"id":"a" """)
        }
        assertEquals(Result.Reason.CORRUPTED, error.reason)
    }

    @Test
    fun `empty file is corrupted`() {
        val error = assertThrows(ContactDataException::class.java) {
            ContactsCodec.decode("")
        }
        assertEquals(Result.Reason.CORRUPTED, error.reason)
    }

    @Test
    fun `duplicate ids are corrupted`() {
        val raw = """
            {"version":1,"contacts":[
              {"id":"a","name":"Maria","phoneNumber":"333"},
              {"id":"a","name":"Giuseppe","phoneNumber":"444"}
            ]}
        """.trimIndent()
        val error = assertThrows(ContactDataException::class.java) { ContactsCodec.decode(raw) }
        assertEquals(Result.Reason.CORRUPTED, error.reason)
    }

    @Test
    fun `contact without a phone number is corrupted`() {
        val raw = """
            {"version":1,"contacts":[{"id":"a","name":"Maria","phoneNumber":"  "}]}
        """.trimIndent()
        val error = assertThrows(ContactDataException::class.java) { ContactsCodec.decode(raw) }
        assertEquals(Result.Reason.CORRUPTED, error.reason)
    }
}
