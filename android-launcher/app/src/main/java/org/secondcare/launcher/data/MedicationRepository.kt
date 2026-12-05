package org.secondcare.launcher.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.secondcare.launcher.core.Result
import org.secondcare.launcher.domain.MedicationReminder
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Promemoria medicina, persistiti in un file JSON dedicato dentro la cartella privata.
 *
 * Stesse garanzie della rubrica (`ContactRepository`):
 * - scrittura atomica `.tmp` + rename;
 * - scritture serializzate da un [Mutex];
 * - un file corrotto non viene mai sovrascritto.
 *
 * La [directory] è iniettabile per i test: il repository non conosce `Context`.
 */
class MedicationRepository(
    private val directory: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    private val file = File(directory, FILE_NAME)
    private val mutex = Mutex()
    private val _reminders = MutableStateFlow<List<MedicationReminder>>(emptyList())

    val reminders: StateFlow<List<MedicationReminder>> = _reminders.asStateFlow()

    suspend fun refresh(): Result<List<MedicationReminder>> = withContext(ioDispatcher) {
        mutex.withLock { guard { loadOrThrow() } }
    }

    suspend fun add(
        title: String,
        hour: Int,
        minute: Int,
        daysOfWeek: Set<Int>,
        highVolumeAlarm: Boolean = false,
        enabled: Boolean = true,
    ): Result<MedicationReminder> {
        val cleanTitle = title.trim()
        val cleanDays = daysOfWeek.toSet()
        if (!isValidInput(cleanTitle, hour, minute, cleanDays)) {
            return Result.Failure(Result.Reason.INVALID_INPUT)
        }

        return withContext(ioDispatcher) {
            mutex.withLock {
                guard {
                    val reminder = MedicationReminder(
                        id = UUID.randomUUID().toString(),
                        title = cleanTitle,
                        hour = hour,
                        minute = minute,
                        daysOfWeek = cleanDays,
                        enabled = enabled,
                        highVolumeAlarm = highVolumeAlarm,
                    )
                    saveOrThrow(loadOrThrow() + reminder)
                    reminder
                }
            }
        }
    }

    suspend fun update(reminder: MedicationReminder): Result<Unit> {
        val clean = reminder.copy(title = reminder.title.trim(), daysOfWeek = reminder.daysOfWeek.toSet())
        if (!isValidInput(clean.title, clean.hour, clean.minute, clean.daysOfWeek)) {
            return Result.Failure(Result.Reason.INVALID_INPUT)
        }

        return withContext(ioDispatcher) {
            mutex.withLock {
                guard {
                    val existing = loadOrThrow()
                    if (existing.none { it.id == clean.id }) {
                        throw ReminderDataException(Result.Reason.NOT_FOUND)
                    }
                    saveOrThrow(existing.map { if (it.id == clean.id) clean else it })
                }
            }
        }
    }

    suspend fun setEnabled(id: String, enabled: Boolean): Result<Unit> = withContext(ioDispatcher) {
        mutex.withLock {
            guard {
                val existing = loadOrThrow()
                if (existing.none { it.id == id }) {
                    throw ReminderDataException(Result.Reason.NOT_FOUND)
                }
                saveOrThrow(existing.map { if (it.id == id) it.copy(enabled = enabled) else it })
            }
        }
    }

    suspend fun remove(id: String): Result<Unit> = withContext(ioDispatcher) {
        mutex.withLock {
            guard {
                val existing = loadOrThrow()
                val remaining = existing.filterNot { it.id == id }
                if (remaining.size == existing.size) {
                    throw ReminderDataException(Result.Reason.NOT_FOUND)
                }
                saveOrThrow(remaining)
            }
        }
    }

    private inline fun <T> guard(block: () -> T): Result<T> = try {
        Result.Success(block())
    } catch (e: ReminderDataException) {
        Result.Failure(e.reason, e)
    } catch (e: IOException) {
        Result.Failure(Result.Reason.STORAGE, e)
    }

    private fun loadOrThrow(): List<MedicationReminder> {
        val loaded = if (file.exists()) {
            MedicationCodec.decode(file.readText(Charsets.UTF_8))
        } else {
            emptyList()
        }
        _reminders.value = loaded
        return loaded
    }

    private fun saveOrThrow(reminders: List<MedicationReminder>) {
        AtomicJsonFile.write(directory, FILE_NAME, MedicationCodec.encode(reminders))
        // Solo dopo che il file è al suo posto: mai pubblicare uno stato non salvato.
        _reminders.value = reminders
    }

    private fun isValidInput(title: String, hour: Int, minute: Int, days: Set<Int>): Boolean =
        title.isNotEmpty() &&
            hour in 0..23 &&
            minute in 0..59 &&
            days.isNotEmpty() &&
            days.all { it in 1..7 }

    companion object {
        const val FILE_NAME: String = "medications.json"
    }
}
