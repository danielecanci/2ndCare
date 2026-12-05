package org.secondcare.launcher.ui

import android.content.Context
import android.os.Build
import org.secondcare.launcher.R
import org.secondcare.launcher.domain.MedicationReminder
import java.text.DateFormat
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Calendar
import java.util.Locale

/**
 * Formattazione dei testi dei promemoria. Nessuna stringa italiana o inglese qui dentro:
 * i nomi dei giorni e delle date vengono dal locale di sistema, le etichette da
 * `strings.xml`.
 */
object ReminderTexts {

    fun time(hour: Int, minute: Int): String = String.format(Locale.ROOT, "%02d:%02d", hour, minute)

    fun dayLabel(context: Context, isoDay: Int): String {
        val locale = appLocale(context)
        val label = DayOfWeek.of(isoDay).getDisplayName(TextStyle.SHORT, locale)
        return label.replaceFirstChar { character ->
            if (character.isLowerCase()) character.titlecase(locale) else character.toString()
        }
    }

    fun daysSummary(context: Context, days: Set<Int>): String {
        if (days.size == MedicationReminder.ALL_DAYS.size && days.containsAll(MedicationReminder.ALL_DAYS)) {
            return context.getString(R.string.reminder_every_day)
        }
        val locale = appLocale(context)
        return days
            .filter { it in 1..7 }
            .sorted()
            .joinToString(", ") { day -> DayOfWeek.of(day).getDisplayName(TextStyle.SHORT, locale) }
    }

    fun date(context: Context, year: Int, month: Int, dayOfMonth: Int): String {
        val calendar = Calendar.getInstance().apply {
            clear()
            set(year, month - 1, dayOfMonth)
        }
        return DateFormat.getDateInstance(DateFormat.LONG, appLocale(context)).format(calendar.time)
    }

    fun advanceLabel(context: Context, minutes: Int): String = when (minutes) {
        0 -> context.getString(R.string.caregiver_appointment_advance_0)
        30 -> context.getString(R.string.caregiver_appointment_advance_30)
        60 -> context.getString(R.string.caregiver_appointment_advance_60)
        120 -> context.getString(R.string.caregiver_appointment_advance_120)
        else -> context.getString(R.string.caregiver_appointment_advance_unknown, minutes)
    }

    fun appLocale(context: Context): Locale {
        val configuration = context.resources.configuration
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            configuration.locales[0]
        } else {
            @Suppress("DEPRECATION")
            configuration.locale
        }
    }
}
