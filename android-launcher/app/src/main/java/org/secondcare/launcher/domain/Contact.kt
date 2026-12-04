package org.secondcare.launcher.domain

import kotlinx.serialization.Serializable

/**
 * Un familiare nella rubrica. Modello puro (AGENTS.md §7): nessun import Android, così
 * serializzazione e regole di validazione si testano sulla JVM, senza emulatore.
 *
 * [photoPath] è un nome di file **relativo** alla cartella privata delle foto
 * (`filesDir/contact_photos`), non un percorso assoluto: se i dati vengono ripristinati
 * da un backup o spostati, il JSON resta valido.
 */
@Serializable
data class Contact(
    val id: String,
    val name: String,
    val phoneNumber: String,
    val photoPath: String? = null,
    val wifiCallUri: String? = null,
) {
    /**
     * Iniziale mostrata al posto della foto quando manca o non è decodificabile
     * (AGENTS.md §8: mai un'icona generica).
     *
     * Usa il primo **code point**, non il primo `Char`: un nome che inizia con un'emoji
     * non deve produrre mezzo carattere invalido.
     */
    val initial: String
        get() {
            val trimmed = name.trim()
            if (trimmed.isEmpty()) return "?"
            return String(Character.toChars(trimmed.codePointAt(0))).uppercase()
        }

    /** `false` se il contatto non è chiamabile: nome o numero mancanti. */
    val isComplete: Boolean
        get() = id.isNotBlank() && name.isNotBlank() && phoneNumber.isNotBlank()
}
