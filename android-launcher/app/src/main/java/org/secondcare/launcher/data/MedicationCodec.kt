package org.secondcare.launcher.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.secondcare.launcher.core.Result
import org.secondcare.launcher.domain.MedicationReminder

/**
 * Contenuto di `medications.json`.
 *
 * L'oggetto esterno con [version] permette di migrare il formato senza indovinare:
 * è lo stesso schema versionato della rubrica (`contacts.json`).
 */
@Serializable
internal data class MedicationRemindersFile(
    val version: Int = CURRENT_VERSION,
    val reminders: List<MedicationReminder> = emptyList(),
) {
    companion object {
        const val CURRENT_VERSION: Int = 1
    }
}

/**
 * Codifica e decodifica dei promemoria medicina. Logica pura, testabile in JVM.
 */
internal object MedicationCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(reminders: List<MedicationReminder>): String =
        json.encodeToString(MedicationRemindersFile.serializer(), MedicationRemindersFile(reminders = reminders))

    @Throws(ReminderDataException::class)
    fun decode(raw: String): List<MedicationReminder> {
        val file = try {
            json.decodeFromString(MedicationRemindersFile.serializer(), raw)
        } catch (e: SerializationException) {
            throw ReminderDataException(Result.Reason.CORRUPTED, e)
        } catch (e: IllegalArgumentException) {
            throw ReminderDataException(Result.Reason.CORRUPTED, e)
        }

        if (file.version > MedicationRemindersFile.CURRENT_VERSION) {
            throw ReminderDataException(Result.Reason.UNSUPPORTED_VERSION)
        }
        if (!file.reminders.isWellFormed()) {
            throw ReminderDataException(Result.Reason.CORRUPTED)
        }
        return file.reminders
    }

    private fun List<MedicationReminder>.isWellFormed(): Boolean {
        if (any { !it.isValid() }) return false
        val ids = map { it.id }
        return ids.size == ids.toSet().size
    }
}

internal fun MedicationReminder.isValid(): Boolean =
    id.isNotBlank() &&
        title.isNotBlank() &&
        hour in 0..23 &&
        minute in 0..59 &&
        daysOfWeek.isNotEmpty() &&
        daysOfWeek.all { it in 1..7 }
