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
import org.secondcare.launcher.domain.AppointmentReminder
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Appuntamenti e visite, persistiti in `appointments.json`.
 *
 * File separato da `medications.json` per non condividere un possibile errore di formato.
 * Un appuntamento confermato resta nel file con `completed = true` e `enabled = false`:
 * la lista del caregiver lo mostra come completato, ma non suona più.
 */
class AppointmentRepository(
    private val directory: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    private val file = File(directory, FILE_NAME)
    private val mutex = Mutex()
    private val _appointments = MutableStateFlow<List<AppointmentReminder>>(emptyList())

    val appointments: StateFlow<List<AppointmentReminder>> = _appointments.asStateFlow()

    suspend fun refresh(): Result<List<AppointmentReminder>> = withContext(ioDispatcher) {
        mutex.withLock { guard { loadOrThrow() } }
    }

    suspend fun add(
        title: String,
        year: Int,
        month: Int,
        dayOfMonth: Int,
        hour: Int,
        minute: Int,
        advanceMinutes: Int,
        highVolumeAlarm: Boolean = false,
        enabled: Boolean = true,
    ): Result<AppointmentReminder> {
        val cleanTitle = title.trim()
        if (!isValidInput(cleanTitle, year, month, dayOfMonth, hour, minute, advanceMinutes)) {
            return Result.Failure(Result.Reason.INVALID_INPUT)
        }

        return withContext(ioDispatcher) {
            mutex.withLock {
                guard {
                    val reminder = AppointmentReminder(
                        id = UUID.randomUUID().toString(),
                        title = cleanTitle,
                        year = year,
                        month = month,
                        dayOfMonth = dayOfMonth,
                        hour = hour,
                        minute = minute,
                        advanceMinutes = advanceMinutes,
                        enabled = enabled,
                        highVolumeAlarm = highVolumeAlarm,
                        completed = false,
                    )
                    saveOrThrow(loadOrThrow() + reminder)
                    reminder
                }
            }
        }
    }

    suspend fun update(reminder: AppointmentReminder): Result<Unit> {
        val clean = reminder.copy(title = reminder.title.trim())
        if (!clean.isValid()) {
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

    /** Conferma "HO FATTO": l'appuntamento non deve più suonare. */
    suspend fun markCompleted(id: String): Result<Unit> = withContext(ioDispatcher) {
        mutex.withLock {
            guard {
                val existing = loadOrThrow()
                if (existing.none { it.id == id }) {
                    throw ReminderDataException(Result.Reason.NOT_FOUND)
                }
                saveOrThrow(existing.map { if (it.id == id) it.confirmed() else it })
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

    private fun loadOrThrow(): List<AppointmentReminder> {
        val loaded = if (file.exists()) {
            AppointmentCodec.decode(file.readText(Charsets.UTF_8))
        } else {
            emptyList()
        }
        _appointments.value = loaded
        return loaded
    }

    private fun saveOrThrow(reminders: List<AppointmentReminder>) {
        AtomicJsonFile.write(directory, FILE_NAME, AppointmentCodec.encode(reminders))
        _appointments.value = reminders
    }

    private fun isValidInput(
        title: String,
        year: Int,
        month: Int,
        dayOfMonth: Int,
        hour: Int,
        minute: Int,
        advanceMinutes: Int,
    ): Boolean = AppointmentReminder(
        id = "validation",
        title = title,
        year = year,
        month = month,
        dayOfMonth = dayOfMonth,
        hour = hour,
        minute = minute,
        advanceMinutes = advanceMinutes,
    ).isValid()

    companion object {
        const val FILE_NAME: String = "appointments.json"
    }
}
