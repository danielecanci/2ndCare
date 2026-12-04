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
import org.secondcare.launcher.core.WifiCallAddress
import org.secondcare.launcher.domain.Contact
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Rubrica locale, persistita in un unico file JSON dentro la cartella privata dell'app.
 *
 * Perché un file e non un database: la rubrica è una lista corta (≤ 6 elementi visibili),
 * non ha query né relazioni, e un JSON leggibile rende ispezionabili i dati di una persona
 * fragile senza strumenti. Un database relazionale qui sarebbe peso senza beneficio
 * (AGENTS.md §5.2).
 *
 * Garanzie:
 * - ogni scrittura è **atomica** (file temporaneo + rename): un'interruzione non può
 *   lasciare un JSON troncato;
 * - le scritture sono serializzate da un [Mutex]: due tap ravvicinati non si sovrascrivono;
 * - un file corrotto **non viene sovrascritto**: [refresh] e [add] falliscono e i dati
 *   restano sul disco per un eventuale recupero manuale.
 *
 * [storageDir] è iniettabile per i test: il repository non conosce `Context`.
 */
class ContactRepository(
    private val directory: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    private val file = File(directory, FILE_NAME)
    private val mutex = Mutex()
    private val _contacts = MutableStateFlow<List<Contact>>(emptyList())

    /**
     * Ultimo elenco letto o scritto con successo. La griglia lo osserva, così un contatto
     * aggiunto dal caregiver compare senza riavviare l'app.
     */
    val contacts: StateFlow<List<Contact>> = _contacts.asStateFlow()

    /** Rilegge il file. In assenza di file restituisce una lista vuota, non un errore. */
    suspend fun refresh(): Result<List<Contact>> = withContext(ioDispatcher) {
        mutex.withLock { guard { loadOrThrow() } }
    }

    /**
     * Aggiunge un contatto e restituisce quello creato (con id generato).
     *
     * Nome e numero vengono salvati già trimmati: un numero con spazi finali passato a
     * `ACTION_DIAL` può fallire sul dispositivo.
     */
    suspend fun add(
        name: String,
        phoneNumber: String,
        photoPath: String? = null,
        wifiCallUri: String? = null,
    ): Result<Contact> {
        val cleanName = name.trim()
        val cleanPhone = phoneNumber.trim()
        val cleanWifi = wifiCallUri?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanName.isEmpty() || cleanPhone.isEmpty() ||
            (cleanWifi != null && !WifiCallAddress.isValid(cleanWifi))
        ) {
            return Result.Failure(Result.Reason.INVALID_INPUT)
        }

        return withContext(ioDispatcher) {
            mutex.withLock {
                guard {
                    val contact = Contact(
                        id = UUID.randomUUID().toString(),
                        name = cleanName,
                        phoneNumber = cleanPhone,
                        photoPath = photoPath?.trim()?.takeIf { it.isNotEmpty() },
                        wifiCallUri = cleanWifi,
                    )
                    saveOrThrow(loadOrThrow() + contact)
                    contact
                }
            }
        }
    }

    suspend fun updateWifiCallUri(id: String, wifiCallUri: String?): Result<Unit> {
        val cleanWifi = wifiCallUri?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanWifi != null && !WifiCallAddress.isValid(cleanWifi)) {
            return Result.Failure(Result.Reason.INVALID_INPUT)
        }
        return withContext(ioDispatcher) {
            mutex.withLock {
                guard {
                    val contacts = loadOrThrow()
                    if (contacts.none { it.id == id }) {
                        throw ContactDataException(Result.Reason.NOT_FOUND)
                    }
                    saveOrThrow(contacts.map {
                        if (it.id == id) it.copy(wifiCallUri = cleanWifi) else it
                    })
                }
            }
        }
    }

    /** Rimuove un contatto. Fallisce con [Result.Reason.NOT_FOUND] se l'id non esiste. */
    suspend fun remove(id: String): Result<Unit> = withContext(ioDispatcher) {
        mutex.withLock {
            guard {
                val existing = loadOrThrow()
                val remaining = existing.filterNot { it.id == id }
                if (remaining.size == existing.size) {
                    throw ContactDataException(Result.Reason.NOT_FOUND)
                }
                saveOrThrow(remaining)
            }
        }
    }

    /**
     * Unico punto in cui le eccezioni attese diventano [Result]. Tutto ciò che non è
     * elencato qui è un bug e deve emergere.
     */
    private inline fun <T> guard(block: () -> T): Result<T> = try {
        Result.Success(block())
    } catch (e: ContactDataException) {
        Result.Failure(e.reason, e)
    } catch (e: IOException) {
        Result.Failure(Result.Reason.STORAGE, e)
    }

    private fun loadOrThrow(): List<Contact> {
        val loaded = if (file.exists()) {
            ContactsCodec.decode(file.readText(Charsets.UTF_8))
        } else {
            emptyList()
        }
        _contacts.value = loaded
        return loaded
    }

    private fun saveOrThrow(contacts: List<Contact>) {
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Cannot create ${directory.absolutePath}")
        }

        val temporary = File(directory, "$FILE_NAME.tmp")
        try {
            temporary.writeText(ContactsCodec.encode(contacts), Charsets.UTF_8)
            replaceFile(temporary)
        } finally {
            // Su Android il rename riesce sempre; questo evita un .tmp orfano se fallisce.
            if (temporary.exists()) temporary.delete()
        }

        // Solo dopo che il file è al suo posto: mai pubblicare uno stato non salvato.
        _contacts.value = contacts
    }

    private fun replaceFile(temporary: File) {
        if (temporary.renameTo(file)) return

        // Fallback per filesystem il cui rename non sovrascrive (es. Windows nei test).
        // Su Android questo ramo non viene raggiunto: il rename è atomico.
        if (file.exists() && !file.delete()) {
            throw IOException("Cannot delete ${file.absolutePath}")
        }
        if (!temporary.renameTo(file)) {
            throw IOException("Cannot replace ${file.absolutePath}")
        }
    }

    companion object {
        const val FILE_NAME: String = "contacts.json"
    }
}
