package org.secondcare.launcher.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.secondcare.launcher.core.Result
import org.secondcare.launcher.domain.AppointmentReminder
import java.time.DateTimeException
import java.time.LocalDate

/**
 * Contenuto di `appointments.json`. File separato da `medications.json`: un errore su un
 * formato non deve rendere illeggibili le medicine.
 */
@Serializable
internal data class AppointmentRemindersFile(
    val version: Int = CURRENT_VERSION,
    val reminders: List<AppointmentReminder> = emptyList(),
) {
    companion object {
        const val CURRENT_VERSION: Int = 1
    }
}

/**
 * Codifica e decodifica degli appuntamenti. Logica pura, testabile in JVM.
 */
internal object AppointmentCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(reminders: List<AppointmentReminder>): String =
        json.encodeToString(AppointmentRemindersFile.serializer(), AppointmentRemindersFile(reminders = reminders))

    @Throws(ReminderDataException::class)
    fun decode(raw: String): List<AppointmentReminder> {
        val file = try {
            json.decodeFromString(AppointmentRemindersFile.serializer(), raw)
        } catch (e: SerializationException) {
            throw ReminderDataException(Result.Reason.CORRUPTED, e)
        } catch (e: IllegalArgumentException) {
            throw ReminderDataException(Result.Reason.CORRUPTED, e)
        }

        if (file.version > AppointmentRemindersFile.CURRENT_VERSION) {
            throw ReminderDataException(Result.Reason.UNSUPPORTED_VERSION)
        }
        if (!file.reminders.isWellFormed()) {
            throw ReminderDataException(Result.Reason.CORRUPTED)
        }
        return file.reminders
    }

    private fun List<AppointmentReminder>.isWellFormed(): Boolean {
        if (any { !it.isValid() }) return false
        val ids = map { it.id }
        return ids.size == ids.toSet().size
    }
}

internal fun AppointmentReminder.isValid(): Boolean {
    if (id.isBlank() || title.isBlank()) return false
    if (hour !in 0..23 || minute !in 0..59) return false
    if (advanceMinutes !in AppointmentReminder.ALLOWED_ADVANCE_MINUTES) return false
    return try {
        LocalDate.of(year, month, dayOfMonth)
        true
    } catch (e: DateTimeException) {
        false
    }
}
