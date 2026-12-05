package org.secondcare.launcher.core

import org.secondcare.launcher.domain.AppointmentReminder
import org.secondcare.launcher.domain.MedicationReminder

/**
 * Ordine di presentazione delle liste nel pannello del caregiver.
 *
 * La logica sta fuori dalla UI: gli appuntamenti sono cronologici, le medicine seguono
 * l'orario della giornata. Il pareggio usa il titolo, così due elementi con lo stesso
 * orario non cambiano posizione a ogni ridisegno.
 */
object ReminderOrdering {

    fun appointments(reminders: List<AppointmentReminder>): List<AppointmentReminder> =
        reminders.sortedWith(
            compareBy<AppointmentReminder>(
                { it.year },
                { it.month },
                { it.dayOfMonth },
                { it.hour },
                { it.minute },
                { it.title.lowercase() },
            ),
        )

    fun medications(reminders: List<MedicationReminder>): List<MedicationReminder> =
        reminders.sortedWith(
            compareBy<MedicationReminder>(
                { it.hour },
                { it.minute },
                { it.title.lowercase() },
            ),
        )
}
