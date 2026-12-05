package org.secondcare.launcher.domain

/**
 * Tipo di allarme mostrato da `ReminderAlarmActivity`.
 *
 * Il tipo decide intestazione, colore, testo vocale e comportamento alla conferma:
 * una medicina resta ricorrente, un appuntamento si chiude per sempre.
 */
enum class ReminderKind {
    MEDICATION,
    APPOINTMENT,
}
