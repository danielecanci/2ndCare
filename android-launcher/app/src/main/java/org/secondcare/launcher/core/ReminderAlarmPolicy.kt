package org.secondcare.launcher.core

/**
 * Regole dell'allarme che non dipendono da Android.
 *
 * Se l'anziano non preme "HO FATTO" entro due minuti, l'allarme tace e viene riproposto
 * dopo cinque minuti. Dopo tre riproposte automatiche si ferma: continuare a suonare senza
 * una risposta non aiuta nessuno e consuma la batteria.
 */
object ReminderAlarmPolicy {

    const val TIMEOUT_MILLIS: Long = 2 * 60 * 1000L
    const val SNOOZE_DELAY_MILLIS: Long = 5 * 60 * 1000L
    const val MAX_AUTO_SNOOZES: Int = 3

    /**
     * Prossimo tentativo di snooze, oppure `null` quando il limite è raggiunto.
     * `currentAttempt` è il numero di snooze già programmati (0 alla prima esposizione).
     */
    fun nextSnoozeAttempt(currentAttempt: Int): Int? =
        if (currentAttempt < MAX_AUTO_SNOOZES) currentAttempt + 1 else null
}
