package org.secondcare.launcher.data

import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Codifica di una lista ordinata di id per `SharedPreferences`.
 *
 * Un `StringSet` perderebbe l'ordine, che qui è il dato: il primo id è il contatto
 * preferito per l'SOS. Il JSON è già una dipendenza del progetto e non richiede un
 * formato artigianale con separatori.
 *
 * La decodifica non lancia mai: una preferenza corrotta non deve impedire all'anziano di
 * usare la home. In quel caso si torna a una lista vuota e l'SOS usa il primo contatto
 * completo ([org.secondcare.launcher.domain.EmergencyContacts]).
 */
object IdListCodec {

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(ids: List<String>): String = json.encodeToString(clean(ids))

    fun decode(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            clean(json.decodeFromString<List<String>>(raw))
        } catch (e: SerializationException) {
            emptyList()
        } catch (e: IllegalArgumentException) {
            emptyList()
        }
    }

    private fun clean(ids: List<String>): List<String> =
        ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
}
