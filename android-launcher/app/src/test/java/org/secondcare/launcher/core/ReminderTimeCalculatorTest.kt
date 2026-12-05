package org.secondcare.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.secondcare.launcher.domain.AppointmentReminder
import org.secondcare.launcher.domain.MedicationReminder
import java.time.LocalDate
import java.time.ZoneId

class ReminderTimeCalculatorTest {

    @Test
    fun `medication scheduled today when the time is still ahead`() {
        val reminder = medication(hour = 9, minute = 0, days = setOf(1))

        val next = ReminderTimeCalculator.nextMedicationOccurrence(
            reminder = reminder,
            nowMillis = instant(2026, 6, 1, 8, 0),
            zone = ZONE,
        )

        assertEquals(instant(2026, 6, 1, 9, 0), next)
    }

    @Test
    fun `medication already passed moves to the next selected day`() {
        val reminder = medication(hour = 9, minute = 0, days = setOf(1))

        val next = ReminderTimeCalculator.nextMedicationOccurrence(
            reminder = reminder,
            nowMillis = instant(2026, 6, 1, 10, 0),
            zone = ZONE,
        )

        // Lunedì 1 giugno 2026, 10:00 → lunedì 8 giugno, 09:00.
        assertEquals(instant(2026, 6, 8, 9, 0), next)
    }

    @Test
    fun `medication on every day finds tomorrow when today is gone`() {
        val reminder = medication(hour = 7, minute = 30, days = MedicationReminder.ALL_DAYS)

        val next = ReminderTimeCalculator.nextMedicationOccurrence(
            reminder = reminder,
            nowMillis = instant(2026, 6, 1, 23, 59),
            zone = ZONE,
        )

        assertEquals(instant(2026, 6, 2, 7, 30), next)
    }

    @Test
    fun `disabled or dayless medication never fires`() {
        assertNull(
            ReminderTimeCalculator.nextMedicationOccurrence(
                medication(hour = 9, minute = 0, days = setOf(1)).copy(enabled = false),
                instant(2026, 6, 1, 8, 0),
                ZONE,
            ),
        )
        assertNull(
            ReminderTimeCalculator.nextMedicationOccurrence(
                medication(hour = 9, minute = 0, days = emptySet()),
                instant(2026, 6, 1, 8, 0),
                ZONE,
            ),
        )
    }

    @Test
    fun `appointment trigger is the visit minus the advance`() {
        val reminder = appointment(year = 2026, month = 6, day = 2, hour = 10, advance = 30)

        val trigger = ReminderTimeCalculator.appointmentTriggerAt(
            reminder = reminder,
            nowMillis = instant(2026, 6, 2, 9, 0),
            zone = ZONE,
        )

        assertEquals(instant(2026, 6, 2, 9, 30), trigger)
    }

    @Test
    fun `appointment on time uses the visit instant`() {
        val reminder = appointment(year = 2026, month = 6, day = 2, hour = 10, advance = 0)

        val trigger = ReminderTimeCalculator.appointmentTriggerAt(
            reminder = reminder,
            nowMillis = instant(2026, 6, 2, 9, 0),
            zone = ZONE,
        )

        assertEquals(instant(2026, 6, 2, 10, 0), trigger)
    }

    @Test
    fun `appointment already started or confirmed never fires`() {
        val past = appointment(year = 2026, month = 6, day = 2, hour = 10, advance = 60)
        assertNull(
            ReminderTimeCalculator.appointmentTriggerAt(
                past,
                instant(2026, 6, 2, 9, 30),
                ZONE,
            ),
        )

        val future = appointment(year = 2026, month = 6, day = 2, hour = 10, advance = 0)
        assertNull(
            ReminderTimeCalculator.appointmentTriggerAt(
                future.confirmed(),
                instant(2026, 6, 2, 9, 0),
                ZONE,
            ),
        )
        assertNull(
            ReminderTimeCalculator.appointmentTriggerAt(
                future.copy(enabled = false),
                instant(2026, 6, 2, 9, 0),
                ZONE,
            ),
        )
    }

    @Test
    fun `impossible appointment date returns null instead of throwing`() {
        val reminder = appointment(year = 2026, month = 2, day = 31, hour = 10, advance = 0)

        assertNull(ReminderTimeCalculator.appointmentAt(reminder, ZONE))
        assertNull(
            ReminderTimeCalculator.appointmentTriggerAt(
                reminder,
                instant(2026, 2, 1, 9, 0),
                ZONE,
            ),
        )
    }

    @Test
    fun `appointment instant is the local visit time`() {
        val reminder = appointment(year = 2026, month = 6, day = 2, hour = 10, advance = 120)

        assertEquals(
            instant(2026, 6, 2, 10, 0),
            ReminderTimeCalculator.appointmentAt(reminder, ZONE),
        )
    }

    @Test
    fun `request codes never overlap between kinds and snoozes`() {
        val id = "3f6c2f5e-5c7a-4f9d-9f2a-2a5c1a5d0001"

        val codes = listOf(
            ReminderRequestCodes.forMedication(id),
            ReminderRequestCodes.forAppointment(id),
            ReminderRequestCodes.forMedicationSnooze(id),
            ReminderRequestCodes.forAppointmentSnooze(id),
        )

        assertEquals(codes.size, codes.toSet().size)
        assertEquals(ReminderRequestCodes.forMedication(id), ReminderRequestCodes.forMedication(id))
        codes.forEach { assertNotEquals(0, it) }
    }

    private fun medication(hour: Int, minute: Int, days: Set<Int>): MedicationReminder =
        MedicationReminder(
            id = "med",
            title = "Cardioaspirin",
            hour = hour,
            minute = minute,
            daysOfWeek = days,
        )

    private fun appointment(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        advance: Int,
    ): AppointmentReminder = AppointmentReminder(
        id = "app",
        title = "Visita",
        year = year,
        month = month,
        dayOfMonth = day,
        hour = hour,
        minute = 0,
        advanceMinutes = advance,
    )

    private fun instant(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDate.of(year, month, day)
            .atTime(hour, minute)
            .atZone(ZONE)
            .toInstant()
            .toEpochMilli()

    private companion object {
        val ZONE: ZoneId = ZoneId.of("Europe/Rome")
    }
}
