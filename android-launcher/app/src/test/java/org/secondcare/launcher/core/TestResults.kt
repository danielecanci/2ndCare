package org.secondcare.launcher.core

/**
 * Helper per i test: estrae il valore di un [Result] di successo o fallisce il test.
 *
 * Necessario perché `Result.Success` è generico e Kotlin non permette di verificarlo a
 * runtime senza cast non controllati; il test resta leggibile lo stesso.
 */
internal fun <T> Result<T>.requireValue(): T {
    val value = valueOrNull()
    if (value == null) throw AssertionError("Atteso Result.Success, ottenuto $this")
    return value
}

internal fun Result<*>.requireFailure(): Result.Failure {
    if (this is Result.Failure) return this
    throw AssertionError("Atteso Result.Failure, ottenuto $this")
}
