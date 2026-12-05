package org.secondcare.launcher.domain

import kotlinx.serialization.Serializable

/**
 * Promemoria ricorrente per un farmaco.
 *
 * [daysOfWeek] usa lo standard ISO: lunedì = 1, domenica = 7. Insieme a tutti e sette i
 * giorni il promemoria suona ogni giorno; un insieme vuoto non è valido e viene rifiutato
 * dal repository, così non esiste un promemoria che non possa mai suonare.
 */
@Serializable
data class MedicationReminder(
    val id: String,
    val title: String,
    val hour: Int,
    val minute: Int,
    val daysOfWeek: Set<Int>,
    val enabled: Boolean = true,
    val highVolumeAlarm: Boolean = false,
) {

    val isEveryDay: Boolean
        get() = daysOfWeek.size == ALL_DAYS.size && daysOfWeek.containsAll(ALL_DAYS)

    companion object {
        /** Giorni ISO: lunedì 1 ... domenica 7. */
        val ALL_DAYS: Set<Int> = (1..7).toSet()
    }
}
