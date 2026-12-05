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
import org.secondcare.launcher.domain.AppointmentReminder
import java.io.File

class AppointmentRepositoryTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var directory: File

    @Before
    fun setUp() {
        directory = File(temporaryFolder.root, "reminders")
    }

    private fun repository() = AppointmentRepository(directory, Dispatchers.Unconfined)

    private fun storedFile() = File(directory, AppointmentRepository.FILE_NAME)

    @Test
    fun `refresh on empty storage returns an empty list without creating a file`() = runBlocking {
        val repository = repository()

        assertEquals(emptyList<AppointmentReminder>(), repository.refresh().requireValue())
        assertFalse(storedFile().exists())
    }

    @Test
    fun `added appointment survives a new repository instance`() = runBlocking {
        repository().add(
            title = "  Visita cardiologo  ",
            year = 2026,
            month = 6,
            dayOfMonth = 2,
            hour = 10,
            minute = 15,
            advanceMinutes = 60,
            highVolumeAlarm = true,
        )

        val afterRestart = repository().refresh().requireValue()

        assertEquals(1, afterRestart.size)
        assertEquals("Visita cardiologo", afterRestart.single().title)
        assertEquals(2026, afterRestart.single().year)
        assertEquals(6, afterRestart.single().month)
        assertEquals(2, afterRestart.single().dayOfMonth)
        assertEquals(10, afterRestart.single().hour)
        assertEquals(15, afterRestart.single().minute)
        assertEquals(60, afterRestart.single().advanceMinutes)
        assertTrue(afterRestart.single().highVolumeAlarm)
        assertTrue(afterRestart.single().enabled)
        assertFalse(afterRestart.single().completed)
    }

    @Test
    fun `add rejects a blank title, an impossible date or an unknown advance`() = runBlocking {
        val repository = repository()

        assertEquals(
            Result.Reason.INVALID_INPUT,
            repository.add("   ", 2026, 6, 2, 10, 0, 0).requireFailure().reason,
        )
        assertEquals(
            Result.Reason.INVALID_INPUT,
            repository.add("Visita", 2026, 2, 31, 10, 0, 0).requireFailure().reason,
        )
        assertEquals(
            Result.Reason.INVALID_INPUT,
            repository.add("Visita", 2026, 6, 2, 10, 0, 45).requireFailure().reason,
        )
        assertFalse(storedFile().exists())
    }

    @Test
    fun `confirmation marks the appointment completed and disabled`() = runBlocking {
        val repository = repository()
        val appointment = repository.add("Visita", 2026, 6, 2, 10, 0, 30).requireValue()

        repository.markCompleted(appointment.id).requireValue()

        val stored = repository.appointments.value.single()
        assertTrue(stored.completed)
        assertFalse(stored.enabled)
    }

    @Test
    fun `update replaces the date and re-enables the appointment`() = runBlocking {
        val repository = repository()
        val appointment = repository.add("Visita", 2026, 6, 2, 10, 0, 0).requireValue()
        repository.markCompleted(appointment.id).requireValue()

        val updated = appointment.copy(
            title = "Visita oculista",
            month = 7,
            dayOfMonth = 4,
            hour = 11,
            advanceMinutes = 120,
            enabled = true,
            completed = false,
        )
        repository.update(updated).requireValue()

        val stored = repository.appointments.value.single()
        assertEquals("Visita oculista", stored.title)
        assertEquals(7, stored.month)
        assertEquals(4, stored.dayOfMonth)
        assertEquals(11, stored.hour)
        assertEquals(120, stored.advanceMinutes)
        assertTrue(stored.enabled)
        assertFalse(stored.completed)
    }

    @Test
    fun `setEnabled and remove change the state flow`() = runBlocking {
        val repository = repository()
        val appointment = repository.add("Visita", 2026, 6, 2, 10, 0, 0).requireValue()

        repository.setEnabled(appointment.id, false).requireValue()
        assertFalse(repository.appointments.value.single().enabled)

        repository.remove(appointment.id).requireValue()
        assertEquals(emptyList<AppointmentReminder>(), repository.appointments.value)
    }

    @Test
    fun `a corrupted file is reported and never overwritten`() = runBlocking {
        directory.mkdirs()
        storedFile().writeText("{ not json", Charsets.UTF_8)
        val broken = storedFile().readText(Charsets.UTF_8)

        val repository = repository()
        assertEquals(Result.Reason.CORRUPTED, repository.refresh().requireFailure().reason)
        assertEquals(
            Result.Reason.CORRUPTED,
            repository.add("Visita", 2026, 6, 2, 10, 0, 0).requireFailure().reason,
        )
        assertEquals(broken, storedFile().readText(Charsets.UTF_8))
    }

    @Test
    fun `medications and appointments live in separate files`() = runBlocking {
        val medications = MedicationRepository(directory, Dispatchers.Unconfined)
        val appointments = AppointmentRepository(directory, Dispatchers.Unconfined)

        medications.add("Cardioaspirin", 8, 0, setOf(1)).requireValue()
        appointments.add("Visita", 2026, 6, 2, 10, 0, 0).requireValue()

        assertTrue(File(directory, MedicationRepository.FILE_NAME).exists())
        assertTrue(File(directory, AppointmentRepository.FILE_NAME).exists())
        assertEquals(1, medications.refresh().requireValue().size)
        assertEquals(1, appointments.refresh().requireValue().size)
    }
}
