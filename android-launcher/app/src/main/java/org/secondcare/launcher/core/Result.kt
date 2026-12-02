package org.secondcare.launcher.core

/**
 * Esito di un'operazione che può fallire in modo **atteso**: file corrotto, disco pieno,
 * input non valido (AGENTS.md §7).
 *
 * Non sostituisce le eccezioni di programmazione (bug veri): quelle devono emergere e far
 * fallire il test, non essere trasformate in un messaggio "gentile".
 *
 * Il payload si legge con [valueOrNull]. Il motivo del fallimento si legge con un cast a
 * [Failure], che non è generico e quindi non richiede type token:
 *
 * ```kotlin
 * if (result is Result.Failure) showMessage(result.reason)
 * ```
 */
sealed interface Result<out T> {

    data class Success<out T>(val value: T) : Result<T> {
        override fun valueOrNull(): T = value
    }

    data class Failure(
        val reason: Reason,
        val cause: Throwable? = null,
    ) : Result<Nothing> {
        override fun valueOrNull(): Nothing? = null
    }

    /**
     * Valore in caso di successo, `null` in caso di fallimento.
     *
     * `T` non deve mai essere nullable quando si usa questo metodo: altrimenti
     * "successo con valore nullo" e "fallimento" diventano indistinguibili.
     */
    fun valueOrNull(): T?

    /**
     * Motivi di fallimento pensati per essere tradotti in un messaggio umano dalla UI
     * (AGENTS.md §8: mai un messaggio tecnico sullo schermo). La [cause] resta nei log.
     */
    enum class Reason {
        /** Il file esiste ma non è JSON valido o non rispetta lo schema. */
        CORRUPTED,

        /** Scritto da una versione più recente dell'app: non lo interpretiamo a caso. */
        UNSUPPORTED_VERSION,

        /** Lettura o scrittura fallita: disco pieno, permessi, filesystem in errore. */
        STORAGE,

        /** L'input dell'utente non è utilizzabile (es. nome o numero vuoti). */
        INVALID_INPUT,

        /** L'elemento richiesto non esiste. */
        NOT_FOUND,
    }
}
