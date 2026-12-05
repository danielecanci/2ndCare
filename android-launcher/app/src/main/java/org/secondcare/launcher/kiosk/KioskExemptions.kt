package org.secondcare.launcher.kiosk

/**
 * Schermate di 2ndCare che il kiosk non deve mai coprire.
 *
 * L'allarme deve restare davanti finché l'anziano non preme "HO FATTO": se Home Guard
 * riportasse la home sopra la sveglia, il solo modo per fermare il suono sarebbe un tasto
 * che l'anziano non vede. La lista è pura e testabile, senza dipendenze Android.
 */
object KioskExemptions {

    const val REMINDER_ALARM_ACTIVITY = "org.secondcare.launcher.ui.ReminderAlarmActivity"

    private val EXEMPT_ACTIVITIES = setOf(REMINDER_ALARM_ACTIVITY)

    fun isExempt(className: String?): Boolean = className != null && className in EXEMPT_ACTIVITIES
}
