package org.secondcare.launcher.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.secondcare.launcher.core.Result
import org.secondcare.launcher.core.requireFailure
import org.secondcare.launcher.core.requireValue
import org.secondcare.launcher.domain.MedicationReminder
import java.io.File

class MedicationRepositoryTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var directory: File

    @Before
    fun setUp() {
        directory = File(temporaryFolder.root, "reminders")
    }

    private fun repository() = MedicationRepository(directory, Dispatchers.Unconfined)

    private fun storedFile() = File(directory, MedicationRepository.FILE_NAME)

    @Test
    fun `refresh on empty storage returns an empty list without creating a file`() = runBlocking {
        val repository = repository()

        assertEquals(emptyList<MedicationReminder>(), repository.refresh().requireValue())
        assertEquals(emptyList<MedicationReminder>(), repository.reminders.value)
        assertFalse(storedFile().exists())
    }

    @Test
    fun `added reminder survives a new repository instance`() = runBlocking {
        repository().add(
            title = "  Cardioaspirin  ",
            hour = 8,
            minute = 30,
            daysOfWeek = setOf(1, 3, 5),
            highVolumeAlarm = true,
        )

        // Simula un riavvio dell'app: nuova istanza, stesso filesystem.
        val afterRestart = repository().refresh().requireValue()

        assertEquals(1, afterRestart.size)
        assertEquals("Cardioaspirin", afterRestart.single().title)
        assertEquals(8, afterRestart.single().hour)
        assertEquals(30, afterRestart.single().minute)
        assertEquals(setOf(1, 3, 5), afterRestart.single().daysOfWeek)
        assertTrue(afterRestart.single().highVolumeAlarm)
        assertTrue(afterRestart.single().enabled)
    }

    @Test
    fun `add publishes the new list through the state flow`() = runBlocking {
        val repository = repository()
        repository.add("Cardioaspirin", 8, 0, setOf(1))

        assertEquals(listOf("Cardioaspirin"), repository.reminders.value.map { it.title })
    }

    @Test
    fun `add rejects invalid time, title or days`() = runBlocking {
        val repository = repository()

        assertEquals(
            Result.Reason.INVALID_INPUT,
            repository.add("   ", 8, 0, setOf(1)).requireFailure().reason,
        )
        assertEquals(
            Result.Reason.INVALID_INPUT,
            repository.add("Cardioaspirin", 24, 0, setOf(1)).requireFailure().reason,
        )
        assertEquals(
            Result.Reason.INVALID_INPUT,
            repository.add("Cardioaspirin", 8, 60, setOf(1)).requireFailure().reason,
        )
        assertEquals(
            Result.Reason.INVALID_INPUT,
            repository.add("Cardioaspirin", 8, 0, emptySet()).requireFailure().reason,
        )
        assertEquals(
            Result.Reason.INVALID_INPUT,
            repository.add("Cardioaspirin", 8, 0, setOf(0, 8)).requireFailure().reason,
        )
        assertFalse(storedFile().exists())
    }

    @Test
    fun `update replaces only the requested reminder`() = runBlocking {
        val repository = repository()
        val first = repository.add("Cardioaspirin", 8, 0, setOf(1)).requireValue()
        repository.add("Metformina", 20, 0, setOf(2)).requireValue()

        val updated = first.copy(title = "Cardioaspirin 100", hour = 9, daysOfWeek = setOf(6, 7))
        repository.update(updated).requireValue()

        val stored = repository.refresh().requireValue()
        assertEquals("Cardioaspirin 100", stored.first { it.id == first.id }.title)
        assertEquals(9, stored.first { it.id == first.id }.hour)
        assertEquals(setOf(6, 7), stored.first { it.id == first.id }.daysOfWeek)
        assertEquals("Metformina", stored.first { it.id != first.id }.title)
    }

    @Test
    fun `setEnabled and remove change the state flow`() = runBlocking {
        val repository = repository()
        val reminder = repository.add("Cardioaspirin", 8, 0, setOf(1)).requireValue()

        repository.setEnabled(reminder.id, false).requireValue()
        assertFalse(repository.reminders.value.single().enabled)

        repository.remove(reminder.id).requireValue()
        assertEquals(emptyList<MedicationReminder>(), repository.reminders.value)
    }

    @Test
    fun `removing or updating an unknown id fails without touching the file`() = runBlocking {
        val repository = repository()
        repository.add("Cardioaspirin", 8, 0, setOf(1)).requireValue()

        assertEquals(
            Result.Reason.NOT_FOUND,
            repository.remove("missing").requireFailure().reason,
        )
        assertEquals(
            Result.Reason.NOT_FOUND,
            repository.setEnabled("missing", false).requireFailure().reason,
        )
        assertEquals(
            Result.Reason.NOT_FOUND,
            repository.update(
                MedicationReminder("missing", "X", 8, 0, setOf(1)),
            ).requireFailure().reason,
        )
        assertEquals(1, repository.refresh().requireValue().size)
    }

    @Test
    fun `a corrupted file is reported and never overwritten`() = runBlocking {
        directory.mkdirs()
        storedFile().writeText("{ not json", Charsets.UTF_8)
        val broken = storedFile().readText(Charsets.UTF_8)

        val repository = repository()
        assertEquals(Result.Reason.CORRUPTED, repository.refresh().requireFailure().reason)
        assertEquals(Result.Reason.CORRUPTED, repository.add("X", 8, 0, setOf(1)).requireFailure().reason)
        assertEquals(broken, storedFile().readText(Charsets.UTF_8))
    }

    @Test
    fun `the file carries the schema version and a future version is rejected`() = runBlocking {
        val repository = repository()
        repository.add("Cardioaspirin", 8, 0, setOf(1)).requireValue()
        assertTrue(storedFile().readText(Charsets.UTF_8).contains("\"version\":1"))

        storedFile().writeText("""{"version":9,"reminders":[]}""", Charsets.UTF_8)
        assertEquals(
            Result.Reason.UNSUPPORTED_VERSION,
            repository.refresh().requireFailure().reason,
        )
    }
}
