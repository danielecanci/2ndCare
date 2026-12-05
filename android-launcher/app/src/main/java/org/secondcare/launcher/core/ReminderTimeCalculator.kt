package org.secondcare.launcher.core

import org.secondcare.launcher.domain.AppointmentReminder
import org.secondcare.launcher.domain.MedicationReminder
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Calcolo puro degli orari degli allarmi. Nessun import Android: i test girano sulla JVM.
 *
 * Tutti i metodi accettano `nowMillis` e la zona oraria come parametri, così il
 * comportamento è verificabile e non dipende dall'orologio della macchina. Il fuso orario
 * arriva dal sistema solo in `ReminderScheduler`; dopo un cambio di fuso le sveglie vengono
 * ricalcolate da `ReminderBootReceiver`.
 */
object ReminderTimeCalculator {

    /**
     * Prossima occorrenza di una medicina, oppure `null` se il promemoria è spento o non
     * ha giorni validi.
     *
     * Se oggi è un giorno previsto ma l'ora è già passata, si passa al prossimo giorno
     * previsto; non si restituisce mai un istante nel passato.
     */
    fun nextMedicationOccurrence(
        reminder: MedicationReminder,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long? {
        if (!reminder.enabled) return null
        val days = reminder.daysOfWeek.filter { it in 1..7 }.toSet()
        if (days.isEmpty()) return null

        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        // Un'intera settimana basta per trovare il prossimo giorno previsto.
        for (offset in 0..7) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            if (date.dayOfWeek.value !in days) continue

            val candidate = date
                .atTime(reminder.hour, reminder.minute)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
            if (candidate > nowMillis) return candidate
        }
        return null
    }

    /**
     * Istante in cui deve partire l'allarme di un appuntamento: l'orario della visita meno
     * il preavviso.
     *
     * Restituisce `null` se l'appuntamento è già stato confermato, è spento, ha una data
     * impossibile o se l'istante di attivazione è già passato.
     */
    fun appointmentTriggerAt(
        reminder: AppointmentReminder,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long? {
        if (!reminder.enabled || reminder.completed) return null
        val appointmentMillis = appointmentAt(reminder, zone) ?: return null
        val trigger = appointmentMillis - reminder.advanceMinutes * MILLIS_PER_MINUTE
        return trigger.takeIf { it > nowMillis }
    }

    /**
     * Orario esatto della visita, utile alla schermata di allarme per mostrare data e ora.
     * `null` solo se la data non esiste (es. 31 febbraio).
     */
    fun appointmentAt(
        reminder: AppointmentReminder,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long? = try {
        LocalDate
            .of(reminder.year, reminder.month, reminder.dayOfMonth)
            .atTime(reminder.hour, reminder.minute)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
    } catch (e: DateTimeException) {
        null
    }

    private const val MILLIS_PER_MINUTE = 60_000L
}
