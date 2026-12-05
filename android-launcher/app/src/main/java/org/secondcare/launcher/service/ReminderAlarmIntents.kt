package org.secondcare.launcher.service

import android.content.Intent
import org.secondcare.launcher.domain.ReminderAlarmRequest
import org.secondcare.launcher.domain.ReminderKind

/**
 * Codifica un [ReminderAlarmRequest] negli extra dell'`Intent`.
 *
 * Un unico punto per scrittura e lettura evita che scheduler, receiver e Activity usino
 * nomi di extra diversi. Un intent incompleto o non valido restituisce `null`: meglio non
 * mostrare nulla che mostrare un allarme con dati inventati.
 */
object ReminderAlarmIntents {

    private const val EXTRA_KIND = "org.secondcare.launcher.extra.REMINDER_KIND"
    private const val EXTRA_ID = "org.secondcare.launcher.extra.REMINDER_ID"
    private const val EXTRA_TITLE = "org.secondcare.launcher.extra.REMINDER_TITLE"
    private const val EXTRA_HOUR = "org.secondcare.launcher.extra.REMINDER_HOUR"
    private const val EXTRA_MINUTE = "org.secondcare.launcher.extra.REMINDER_MINUTE"
    private const val EXTRA_DAYS = "org.secondcare.launcher.extra.REMINDER_DAYS"
    private const val EXTRA_YEAR = "org.secondcare.launcher.extra.REMINDER_YEAR"
    private const val EXTRA_MONTH = "org.secondcare.launcher.extra.REMINDER_MONTH"
    private const val EXTRA_DAY = "org.secondcare.launcher.extra.REMINDER_DAY"
    private const val EXTRA_ADVANCE = "org.secondcare.launcher.extra.REMINDER_ADVANCE"
    private const val EXTRA_HIGH_VOLUME = "org.secondcare.launcher.extra.REMINDER_HIGH_VOLUME"
    private const val EXTRA_SNOOZE_ATTEMPT = "org.secondcare.launcher.extra.REMINDER_SNOOZE_ATTEMPT"
    private const val EXTRA_TEST = "org.secondcare.launcher.extra.REMINDER_TEST"

    fun write(intent: Intent, request: ReminderAlarmRequest): Intent = intent.apply {
        putExtra(EXTRA_KIND, request.kind.name)
        putExtra(EXTRA_ID, request.id)
        putExtra(EXTRA_TITLE, request.title)
        putExtra(EXTRA_HOUR, request.hour)
        putExtra(EXTRA_MINUTE, request.minute)
        putIntegerArrayListExtra(EXTRA_DAYS, ArrayList(request.daysOfWeek))
        putExtra(EXTRA_YEAR, request.year)
        putExtra(EXTRA_MONTH, request.month)
        putExtra(EXTRA_DAY, request.dayOfMonth)
        putExtra(EXTRA_ADVANCE, request.advanceMinutes)
        putExtra(EXTRA_HIGH_VOLUME, request.highVolumeAlarm)
        putExtra(EXTRA_SNOOZE_ATTEMPT, request.snoozeAttempt)
        putExtra(EXTRA_TEST, request.isTest)
    }

    fun read(intent: Intent?): ReminderAlarmRequest? {
        val source = intent ?: return null
        val kindName = source.getStringExtra(EXTRA_KIND) ?: return null
        val kind = ReminderKind.values().firstOrNull { it.name == kindName } ?: return null
        val id = source.getStringExtra(EXTRA_ID)?.takeIf { it.isNotBlank() } ?: return null
        val title = source.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: return null
        val hour = source.getIntExtra(EXTRA_HOUR, -1)
        val minute = source.getIntExtra(EXTRA_MINUTE, -1)
        if (hour !in 0..23 || minute !in 0..59) return null

        return ReminderAlarmRequest(
            kind = kind,
            id = id,
            title = title,
            hour = hour,
            minute = minute,
            daysOfWeek = source.getIntegerArrayListExtra(EXTRA_DAYS)?.toSet().orEmpty(),
            year = source.getIntExtra(EXTRA_YEAR, 0),
            month = source.getIntExtra(EXTRA_MONTH, 0),
            dayOfMonth = source.getIntExtra(EXTRA_DAY, 0),
            advanceMinutes = source.getIntExtra(EXTRA_ADVANCE, 0),
            highVolumeAlarm = source.getBooleanExtra(EXTRA_HIGH_VOLUME, false),
            snoozeAttempt = source.getIntExtra(EXTRA_SNOOZE_ATTEMPT, 0),
            isTest = source.getBooleanExtra(EXTRA_TEST, false),
        )
    }
}
