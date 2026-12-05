package org.secondcare.launcher.domain

import kotlinx.serialization.Serializable

/**
 * Appuntamento o visita con data e ora esatte.
 *
 * [month] va da 1 (gennaio) a 12 (dicembre), come `java.time`: il `DatePicker` di Android
 * usa invece 0–11 e la conversione avviene solo nella UI.
 *
 * [advanceMinutes] è il preavviso e può valere solo 0, 30, 60 o 120 minuti. Un appuntamento
 * confermato diventa `completed = true` e `enabled = false`: non deve più risuonare.
 */
@Serializable
data class AppointmentReminder(
    val id: String,
    val title: String,
    val year: Int,
    val month: Int,
    val dayOfMonth: Int,
    val hour: Int,
    val minute: Int,
    val advanceMinutes: Int,
    val enabled: Boolean = true,
    val highVolumeAlarm: Boolean = false,
    val completed: Boolean = false,
) {

    /** Conferma dell'anziano: l'appuntamento è passato e non deve risuonare. */
    fun confirmed(): AppointmentReminder = copy(completed = true, enabled = false)

    companion object {
        val ALLOWED_ADVANCE_MINUTES: Set<Int> = setOf(0, 30, 60, 120)
    }
}
