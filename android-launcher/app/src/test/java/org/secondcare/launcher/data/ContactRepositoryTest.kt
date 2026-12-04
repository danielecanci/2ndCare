package org.secondcare.launcher.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.secondcare.launcher.core.Result
import org.secondcare.launcher.core.requireFailure
import org.secondcare.launcher.core.requireValue
import org.secondcare.launcher.domain.Contact
import java.io.File

class ContactRepositoryTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var directory: File

    @Before
    fun setUp() {
        directory = File(temporaryFolder.root, "contacts")
    }

    private fun repository() = ContactRepository(directory, Dispatchers.Unconfined)

    private fun storedFile() = File(directory, ContactRepository.FILE_NAME)

    @Test
    fun `refresh on empty storage returns an empty list without creating a file`() = runBlocking {
        val repository = repository()

        assertEquals(emptyList<Contact>(), repository.refresh().requireValue())
        assertEquals(emptyList<Contact>(), repository.contacts.value)
        assertFalse(storedFile().exists())
    }

    @Test
    fun `added contact survives a new repository instance`() = runBlocking {
        repository().add(name = "  Maria  ", phoneNumber = " 333 1234567 ")

        // Simula un riavvio dell'app: nuova istanza, stesso filesystem.
        val afterRestart = repository().refresh().requireValue()

        assertEquals(1, afterRestart.size)
        assertEquals("Maria", afterRestart.single().name)
        assertEquals("333 1234567", afterRestart.single().phoneNumber)
        assertNull(afterRestart.single().photoPath)
    }

    @Test
    fun `add publishes the new list through the state flow`() = runBlocking {
        val repository = repository()
        repository.add(name = "Maria", phoneNumber = "333")

        assertEquals(listOf("Maria"), repository.contacts.value.map { it.name })
    }

    @Test
    fun `add rejects a blank name or phone number`() = runBlocking {
        val repository = repository()

        val blankName = repository.add(name = "   ", phoneNumber = "333").requireFailure()
        val blankPhone = repository.add(name = "Maria", phoneNumber = "").requireFailure()

        assertEquals(Result.Reason.INVALID_INPUT, blankName.reason)
        assertEquals(Result.Reason.INVALID_INPUT, blankPhone.reason)
        assertFalse(storedFile().exists())
    }

    @Test
    fun `remove deletes only the requested contact`() = runBlocking {
        val repository = repository()
        repository.add(name = "Maria", phoneNumber = "333")
        repository.add(name = "Giuseppe", phoneNumber = "444")
        val mariaId = repository.contacts.value.first { it.name == "Maria" }.id

        repository.remove(mariaId).requireValue()

        assertEquals(listOf("Giuseppe"), repository().refresh().requireValue().map { it.name })
    }

    @Test
    fun `remove of an unknown id fails without touching the file`() = runBlocking {
        val repository = repository()
        repository.add(name = "Maria", phoneNumber = "333")
        val before = storedFile().readText()

        val failure = repository.remove("id-inesistente").requireFailure()

        assertEquals(Result.Reason.NOT_FOUND, failure.reason)
        assertEquals(before, storedFile().readText())
    }

    @Test
    fun `a corrupted file is reported and never overwritten`() = runBlocking {
        directory.mkdirs()
        storedFile().writeText("{ questo non e' json", Charsets.UTF_8)
        val repository = repository()

        assertEquals(Result.Reason.CORRUPTED, repository.refresh().requireFailure().reason)
        assertEquals(
            Result.Reason.CORRUPTED,
            repository.add(name = "Maria", phoneNumber = "333").requireFailure().reason,
        )
        assertEquals("{ questo non e' json", storedFile().readText(Charsets.UTF_8))
        assertEquals(emptyList<Contact>(), repository.contacts.value)
    }

    @Test
    fun `writes leave no temporary file behind`() = runBlocking {
        repository().add(name = "Maria", phoneNumber = "333")

        val leftovers = directory.listFiles()?.map { it.name } ?: emptyList()
        assertEquals(listOf(ContactRepository.FILE_NAME), leftovers)
    }

    @Test
    fun `concurrent adds do not lose contacts`() = runBlocking {
        val repository = repository()

        coroutineScope {
            (1..10).map { index ->
                async { repository.add(name = "Persona $index", phoneNumber = "333$index") }
            }.awaitAll()
        }

        val stored = repository().refresh().requireValue()
        assertEquals(10, stored.size)
        assertEquals((1..10).map { "Persona $it" }.toSet(), stored.map { it.name }.toSet())
    }

    @Test
    fun `wifi address can be added updated and cleared without changing other fields`() = runBlocking {
        val repository = repository()
        val contact = repository.add("Maria", "333", "photo.jpg", " sip:maria@example.org ").requireValue()
        assertEquals("sip:maria@example.org", contact.wifiCallUri)

        repository.updateWifiCallUri(contact.id, "sip:other@example.org").requireValue()
        val updated = repository().refresh().requireValue().single()
        assertEquals(contact.copy(wifiCallUri = "sip:other@example.org"), updated)

        repository.updateWifiCallUri(contact.id, "").requireValue()
        assertNull(repository().refresh().requireValue().single().wifiCallUri)
    }

    @Test
    fun `invalid wifi address and unknown contact do not modify storage`() = runBlocking {
        val repository = repository()
        val contact = repository.add("Maria", "333").requireValue()
        val before = storedFile().readText()
        assertEquals(
            Result.Reason.INVALID_INPUT,
            repository.updateWifiCallUri(contact.id, "https://example.org").requireFailure().reason,
        )
        assertEquals(
            Result.Reason.NOT_FOUND,
            repository.updateWifiCallUri("missing", "sip:maria@example.org").requireFailure().reason,
        )
        assertEquals(
            Result.Reason.INVALID_INPUT,
            repository.add("Other", "444", wifiCallUri = "sip:bad").requireFailure().reason,
        )
        assertEquals(before, storedFile().readText())
    }
}
