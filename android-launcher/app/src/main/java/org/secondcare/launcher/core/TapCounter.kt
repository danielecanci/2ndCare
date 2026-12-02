package org.secondcare.launcher.core

/**
 * Rileva una sequenza di tap ravvicinati senza dipendere da Android: la logica si testa
 * sulla JVM.
 *
 * Usato per l'uscita caregiver (5 tap nell'angolo, `memory.md` §8 punto 6): deve essere
 * invisibile all'anziano e non deve interferire con i tap sui contatti.
 */
class TapCounter(
    private val requiredTaps: Int = REQUIRED_TAPS,
    private val windowMillis: Long = WINDOW_MILLIS,
) {

    private var taps = 0
    private var firstTapAt = 0L

    /**
     * Registra un tap e restituisce `true` solo quando la sequenza è completa.
     * Dopo un successo il contatore riparte da zero.
     */
    fun register(now: Long): Boolean {
        if (taps == 0 || now - firstTapAt > windowMillis) {
            taps = 1
            firstTapAt = now
            return requiredTaps <= 1
        }

        taps++
        if (taps >= requiredTaps) {
            reset()
            return true
        }
        return false
    }

    private fun reset() {
        taps = 0
        firstTapAt = 0L
    }

    companion object {
        const val REQUIRED_TAPS: Int = 5
        const val WINDOW_MILLIS: Long = 2_500
    }
}
