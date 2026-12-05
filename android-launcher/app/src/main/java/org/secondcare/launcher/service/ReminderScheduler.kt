package org.secondcare.launcher.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import org.secondcare.launcher.core.ReminderRequestCodes
import org.secondcare.launcher.core.ReminderTimeCalculator
import org.secondcare.launcher.domain.AppointmentReminder
import org.secondcare.launcher.domain.MedicationReminder
import org.secondcare.launcher.domain.ReminderAlarmRequest
import org.secondcare.launcher.domain.ReminderKind
import java.time.ZoneId
import java.util.Locale

/**
 * Programmazione delle sveglie con [AlarmManager].
 *
 * Fire OS 5 è API 22 e non conosce `setExactAndAllowWhileIdle`: lì si usa `setExact`.
 * Da API 23 la sveglia esatta passa anche in Doze; da API 31, se il sistema non concede il
 * permesso per le sveglie esatte, si ripiega su `setAndAllowWhileIdle` invece di lasciare
 * il promemoria senza allarme. I `PendingIntent` usano `FLAG_IMMUTABLE` solo da API 23.
 */
class ReminderScheduler(
    private val context: Context,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    fun scheduleMedication(
        reminder: MedicationReminder,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        if (!reminder.enabled) {
            cancelMedication(reminder.id)
            return false
        }
        val triggerAt = ReminderTimeCalculator.nextMedicationOccurrence(reminder, nowMillis, zone)
        if (triggerAt == null) {
            cancelMedication(reminder.id)
            return false
        }
        return setAlarm(
            triggerAtMillis = triggerAt,
            requestCode = ReminderRequestCodes.forMedication(reminder.id),
            action = ACTION_MEDICATION,
            request = ReminderAlarmRequest.medication(reminder),
        )
    }

    fun scheduleAppointment(
        reminder: AppointmentReminder,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        val triggerAt = ReminderTimeCalculator.appointmentTriggerAt(reminder, nowMillis, zone)
        if (triggerAt == null) {
            cancelAppointment(reminder.id)
            return false
        }
        return setAlarm(
            triggerAtMillis = triggerAt,
            requestCode = ReminderRequestCodes.forAppointment(reminder.id),
            action = ACTION_APPOINTMENT,
            request = ReminderAlarmRequest.appointment(reminder),
        )
    }

    /**
     * Snooze dopo il timeout o dopo un `Back` esplicito. Il numero di tentativo viaggia
     * negli extra, così la schermata sa quando fermarsi.
     */
    fun scheduleSnooze(request: ReminderAlarmRequest, triggerAtMillis: Long): Boolean {
        val code = when (request.kind) {
            ReminderKind.MEDICATION -> ReminderRequestCodes.forMedicationSnooze(request.id)
            ReminderKind.APPOINTMENT -> ReminderRequestCodes.forAppointmentSnooze(request.id)
        }
        return setAlarm(triggerAtMillis, code, ACTION_SNOOZE, request)
    }

    fun scheduleAll(
        medications: List<MedicationReminder>,
        appointments: List<AppointmentReminder>,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        medications.forEach { scheduleMedication(it, nowMillis) }
        appointments.forEach { scheduleAppointment(it, nowMillis) }
    }

    fun cancelMedication(id: String) {
        cancel(ACTION_MEDICATION, ReminderRequestCodes.forMedication(id), ReminderKind.MEDICATION, id)
        cancel(
            ACTION_SNOOZE,
            ReminderRequestCodes.forMedicationSnooze(id),
            ReminderKind.MEDICATION,
            id,
        )
    }

    fun cancelAppointment(id: String) {
        cancel(
            ACTION_APPOINTMENT,
            ReminderRequestCodes.forAppointment(id),
            ReminderKind.APPOINTMENT,
            id,
        )
        cancel(
            ACTION_SNOOZE,
            ReminderRequestCodes.forAppointmentSnooze(id),
            ReminderKind.APPOINTMENT,
            id,
        )
    }

    private fun setAlarm(
        triggerAtMillis: Long,
        requestCode: Int,
        action: String,
        request: ReminderAlarmRequest,
    ): Boolean {
        val manager = alarmManager ?: return false
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            alarmIntent(action, request.kind, request.id, request),
            pendingIntentFlags(),
        )

        val exactAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.canScheduleExactAlarms()
        } else {
            true
        }

        return try {
            when {
                !exactAllowed -> setInexact(manager, triggerAtMillis, pendingIntent)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ->
                    manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)

                else ->
                    manager.setExact(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
            true
        } catch (e: SecurityException) {
            // Permesso revocato mentre l'app era in esecuzione: meglio una sveglia
            // inesatta che un promemoria perso.
            setInexact(manager, triggerAtMillis, pendingIntent)
            true
        }
    }

    private fun setInexact(manager: AlarmManager, triggerAtMillis: Long, pendingIntent: PendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            manager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }

    private fun cancel(action: String, requestCode: Int, kind: ReminderKind, id: String) {
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            alarmIntent(action, kind, id, null),
            pendingIntentFlags(),
        )
        pendingIntent.cancel()
    }

    private fun alarmIntent(
        action: String,
        kind: ReminderKind,
        id: String,
        request: ReminderAlarmRequest?,
    ): Intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
        this.action = action
        data = Uri.parse("secondcare://reminder/${kind.name.lowercase(Locale.ROOT)}/$id")
        if (request != null) ReminderAlarmIntents.write(this, request)
    }

    private fun pendingIntentFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

    companion object {
        const val ACTION_MEDICATION = "org.secondcare.launcher.action.MEDICATION_ALARM"
        const val ACTION_APPOINTMENT = "org.secondcare.launcher.action.APPOINTMENT_ALARM"
        const val ACTION_SNOOZE = "org.secondcare.launcher.action.REMINDER_SNOOZE_ALARM"
    }
}
