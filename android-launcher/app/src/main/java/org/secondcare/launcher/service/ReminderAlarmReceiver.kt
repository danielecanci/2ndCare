package org.secondcare.launcher.service

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.secondcare.launcher.core.Graph
import org.secondcare.launcher.core.ReminderAlarmPolicy
import org.secondcare.launcher.domain.ReminderAlarmRequest
import org.secondcare.launcher.domain.ReminderKind
import org.secondcare.launcher.ui.ReminderAlarmActivity

/**
 * Riceve la sveglia esatta e apre la schermata dell'allarme.
 *
 * Per una medicina riprogramma subito la prossima occorrenza: il `PendingIntent` appena
 * consumato non si ripete da solo. Se l'apertura della schermata fallisce (Android recente
 * limita gli avvii in background) prova a riproporre l'allarme come snooze, senza superare
 * il limite automatico.
 */
class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val request = ReminderAlarmIntents.read(intent) ?: return

        if (request.kind == ReminderKind.MEDICATION && !request.isTest) {
            Graph.reminderScheduler.scheduleMedication(request.asMedication())
        }

        val screen = Intent(context, ReminderAlarmActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            ReminderAlarmIntents.write(this, request)
        }

        try {
            context.startActivity(screen)
        } catch (e: ActivityNotFoundException) {
            retryLater(request)
        } catch (e: SecurityException) {
            retryLater(request)
        }
    }

    private fun retryLater(request: ReminderAlarmRequest) {
        if (request.isTest) return
        val nextAttempt = ReminderAlarmPolicy.nextSnoozeAttempt(request.snoozeAttempt) ?: return
        Graph.reminderScheduler.scheduleSnooze(
            request = request.copy(snoozeAttempt = nextAttempt),
            triggerAtMillis = System.currentTimeMillis() + ReminderAlarmPolicy.SNOOZE_DELAY_MILLIS,
        )
    }
}
