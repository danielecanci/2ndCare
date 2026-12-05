package org.secondcare.launcher.core

/**
 * Request code degli allarmi, divisi in intervalli che non si sovrappongono.
 *
 * Medicina, appuntamenti e snooze devono poter coesistere: un `requestCode` condiviso
 * farebbe sovrascrivere un `PendingIntent` all'altro e un allarme sparirebbe. Hash e
 * intervalli rendono la collisione fra categorie impossibile; la stessa categoria usa lo
 * stesso codice per lo stesso id, così la riprogrammazione sostituisce l'allarme giusto.
 */
object ReminderRequestCodes {

    const val MEDICATION_BASE = 100_000
    const val APPOINTMENT_BASE = 200_000
    const val MEDICATION_SNOOZE_BASE = 300_000
    const val APPOINTMENT_SNOOZE_BASE = 400_000

    private const val SPAN = 100_000

    fun forMedication(id: String): Int = MEDICATION_BASE + offset(id)

    fun forAppointment(id: String): Int = APPOINTMENT_BASE + offset(id)

    fun forMedicationSnooze(id: String): Int = MEDICATION_SNOOZE_BASE + offset(id)

    fun forAppointmentSnooze(id: String): Int = APPOINTMENT_SNOOZE_BASE + offset(id)

    private fun offset(id: String): Int = (id.hashCode() and Int.MAX_VALUE) % SPAN
}
