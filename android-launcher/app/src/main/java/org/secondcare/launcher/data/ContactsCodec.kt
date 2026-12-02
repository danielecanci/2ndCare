package org.secondcare.launcher.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.secondcare.launcher.core.Result
import org.secondcare.launcher.domain.Contact

/**
 * Errore **atteso** del livello dati, con un motivo traducibile in UI.
 *
 * Internamente il repository usa eccezioni perché le operazioni di I/O sono sequenziali e
 * leggibili così; la conversione in [Result] avviene in un solo punto (`guard`). Il
 * chiamante non vede mai questa eccezione.
 */
internal class ContactDataException(
    val reason: Result.Reason,
    cause: Throwable? = null,
) : Exception(cause)

/**
 * Contenuto di `contacts.json`.
 *
 * L'oggetto esterno con [version] esiste per poter migrare il formato: un array nudo non
 * lascia spazio a un campo di versione, e la rubrica è l'unico modo che l'anziano ha di
 * chiamare qualcuno.
 */
@Serializable
internal data class ContactsFile(
    val version: Int = CURRENT_VERSION,
    val contacts: List<Contact> = emptyList(),
) {
    companion object {
        const val CURRENT_VERSION: Int = 1
    }
}

/**
 * Codifica e decodifica della rubrica. Logica pura, testabile sulla JVM senza Robolectric.
 *
 * La decodifica **rifiuta** un file scritto da una versione futura invece di interpretarlo
 * a caso: meglio un errore visibile che una rubrica con i nomi sbagliati.
 */
internal object ContactsCodec {

    private val json = Json {
        // Un campo aggiunto da una versione futura non deve impedire la lettura.
        ignoreUnknownKeys = true
        // `version` va scritto sempre, anche quando coincide col default.
        encodeDefaults = true
    }

    fun encode(contacts: List<Contact>): String =
        json.encodeToString(ContactsFile.serializer(), ContactsFile(contacts = contacts))

    @Throws(ContactDataException::class)
    fun decode(raw: String): List<Contact> {
        val file = try {
            json.decodeFromString(ContactsFile.serializer(), raw)
        } catch (e: SerializationException) {
            // Include MissingFieldException: JSON valido ma schema diverso.
            throw ContactDataException(Result.Reason.CORRUPTED, e)
        } catch (e: IllegalArgumentException) {
            throw ContactDataException(Result.Reason.CORRUPTED, e)
        }

        if (file.version > ContactsFile.CURRENT_VERSION) {
            throw ContactDataException(Result.Reason.UNSUPPORTED_VERSION)
        }
        if (!file.contacts.isWellFormed()) {
            throw ContactDataException(Result.Reason.CORRUPTED)
        }
        return file.contacts
    }

    /**
     * Un file modificato a mano o un bug di scrittura non devono entrare in memoria:
     * un id duplicato renderebbe ambigua la cancellazione, un contatto senza numero
     * sarebbe un pulsante che non chiama nessuno.
     */
    private fun List<Contact>.isWellFormed(): Boolean {
        if (any { !it.isComplete }) return false
        val ids = map { it.id }
        return ids.size == ids.toSet().size
    }
}
