package org.secondcare.launcher.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import org.secondcare.launcher.core.Graph

/**
 * Riprogramma tutte le sveglie dopo eventi che le invalidano: riavvio, cambio ora, cambio
 * fuso orario e aggiornamento dell'APK (`adb install -r`).
 *
 * `AlarmManager` perde le sveglie al riavvio e non ricalcola l'ora dopo un cambio di fuso;
 * senza questo receiver l'anziano non riceverebbe più il promemoria. `goAsync` tiene vivo
 * il processo per il tempo della lettura dei due JSON.
 */
class ReminderBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val pendingResult = goAsync()
        Graph.appScope.launch {
            try {
                // In caso di lettura fallita si riprogramma ciò che è già in memoria:
                // meglio una sveglia in meno che nessuna.
                val medications = Graph.medicationRepository.refresh().valueOrNull()
                    ?: Graph.medicationRepository.reminders.value
                val appointments = Graph.appointmentRepository.refresh().valueOrNull()
                    ?: Graph.appointmentRepository.appointments.value

                Graph.reminderScheduler.scheduleAll(
                    medications = medications.filter { it.enabled },
                    appointments = appointments.filter { it.enabled && !it.completed },
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }
}
