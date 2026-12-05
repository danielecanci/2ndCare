package org.secondcare.launcher.domain

/**
 * Tutto ciò che serve alla schermata di allarme, senza dover rileggere il disco mentre
 * l'anziano sta guardando lo schermo.
 *
 * Viene costruito dal repository quando si programma l'allarme, poi viaggia negli extra
 * dell'`Intent` fino a `ReminderAlarmActivity`. La logica di calcolo degli orari resta in
 * `ReminderTimeCalculator`, non qui.
 */
data class ReminderAlarmRequest(
    val kind: ReminderKind,
    val id: String,
    val title: String,
    val hour: Int,
    val minute: Int,
    val daysOfWeek: Set<Int> = emptySet(),
    val year: Int = 0,
    val month: Int = 0,
    val dayOfMonth: Int = 0,
    val advanceMinutes: Int = 0,
    val highVolumeAlarm: Boolean = false,
    val snoozeAttempt: Int = 0,
    val isTest: Boolean = false,
) {

    fun asMedication(): MedicationReminder = MedicationReminder(
        id = id,
        title = title,
        hour = hour,
        minute = minute,
        daysOfWeek = daysOfWeek,
        enabled = true,
        highVolumeAlarm = highVolumeAlarm,
    )

    fun asAppointment(): AppointmentReminder = AppointmentReminder(
        id = id,
        title = title,
        year = year,
        month = month,
        dayOfMonth = dayOfMonth,
        hour = hour,
        minute = minute,
        advanceMinutes = advanceMinutes,
        enabled = true,
        highVolumeAlarm = highVolumeAlarm,
        completed = false,
    )

    companion object {

        fun medication(
            reminder: MedicationReminder,
            snoozeAttempt: Int = 0,
            isTest: Boolean = false,
        ): ReminderAlarmRequest = ReminderAlarmRequest(
            kind = ReminderKind.MEDICATION,
            id = reminder.id,
            title = reminder.title,
            hour = reminder.hour,
            minute = reminder.minute,
            daysOfWeek = reminder.daysOfWeek,
            highVolumeAlarm = reminder.highVolumeAlarm,
            snoozeAttempt = snoozeAttempt,
            isTest = isTest,
        )

        fun appointment(
            reminder: AppointmentReminder,
            snoozeAttempt: Int = 0,
            isTest: Boolean = false,
        ): ReminderAlarmRequest = ReminderAlarmRequest(
            kind = ReminderKind.APPOINTMENT,
            id = reminder.id,
            title = reminder.title,
            hour = reminder.hour,
            minute = reminder.minute,
            year = reminder.year,
            month = reminder.month,
            dayOfMonth = reminder.dayOfMonth,
            advanceMinutes = reminder.advanceMinutes,
            highVolumeAlarm = reminder.highVolumeAlarm,
            snoozeAttempt = snoozeAttempt,
            isTest = isTest,
        )
    }
}
