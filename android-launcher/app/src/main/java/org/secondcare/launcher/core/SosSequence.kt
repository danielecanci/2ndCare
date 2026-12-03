package org.secondcare.launcher.core

/**
 * Stato della doppia conferma SOS: pressione prolungata, poi conto alla rovescia.
 *
 * È una macchina a stati pura: il tempo entra sempre come parametro, così i test non
 * aspettano due secondi veri e la UI può guidarla con un tick periodico.
 */
sealed interface SosState {

    data object Idle : SosState

    data class Holding(val startedAt: Long) : SosState

    data class Counting(val startedAt: Long, val deadline: Long) : SosState

    data class Triggered(val at: Long) : SosState
}

/**
 * Doppia conferma anti-tocco accidentale (`memory.md` §8 punto 5):
 *
 * 1. l'anziano deve tenere premuto il pulsante per [HOLD_MILLIS] (2 s);
 * 2. al rilascio parte un conto alla rovescia di [COUNTDOWN_MILLIS] (3 s) annullabile.
 *
 * Il countdown **non** si ferma se il dito scivola: si annulla solo con [cancel], cioè con
 * un'azione esplicita. È il secondo "sì" dell'utente, non l'assenza di un tocco.
 *
 * Con TalkBack attivo [requiresHold] è `false` (vedi [SosPolicy]): la pressione prolungata
 * è difficile da scoprire con l'esplorazione tattile, quindi resta solo il countdown.
 */
class SosSequence(
    private val requiresHold: Boolean = true,
    private val holdMillis: Long = HOLD_MILLIS,
    private val countdownMillis: Long = COUNTDOWN_MILLIS,
) {

    var state: SosState = SosState.Idle
        private set

    /** Inizio della pressione. Ignorata se la sequenza è già partita. */
    fun press(now: Long): SosState {
        if (state !is SosState.Idle) return state
        state = if (requiresHold) {
            SosState.Holding(now)
        } else {
            SosState.Counting(now, now + countdownMillis)
        }
        return state
    }

    /**
     * Fine della pressione. Durante la pressione annulla (il primo "sì" non è arrivato);
     * durante il countdown **non** annulla: il dito può scivolare, l'emergenza no.
     *
     * Avanza prima il tempo: chi rilascia a 2,05 s non deve perdere l'SOS solo perché il
     * tick successivo non è ancora arrivato.
     */
    fun release(now: Long): SosState {
        state = advance(state, now)
        if (state is SosState.Holding) state = SosState.Idle
        return state
    }

    /**
     * Avanza il tempo. Va chiamato almeno ogni 100 ms dalla UI: un tick in ritardo non
     * perde la scadenza, perché il confronto è sulla deadline e non sul numero di tick.
     */
    fun tick(now: Long): SosState {
        state = advance(state, now)
        return state
    }

    /**
     * Annulla il countdown, anche all'ultimo istante. Dopo [SosState.Triggered] non fa
     * nulla: la chiamata è già partita.
     */
    fun cancel(): SosState {
        if (state is SosState.Triggered) return state
        state = SosState.Idle
        return state
    }

    /** Riporta la macchina a [SosState.Idle] dopo che la chiamata è stata avviata. */
    fun reset() {
        state = SosState.Idle
    }

    /** Secondi interi da mostrare nel countdown (3, 2, 1). Zero fuori dal countdown. */
    fun remainingSeconds(now: Long): Int {
        val current = state as? SosState.Counting ?: return 0
        val remaining = current.deadline - now
        return if (remaining <= 0) 0 else ((remaining + 999) / 1_000).toInt()
    }

    private fun advance(current: SosState, now: Long): SosState = when (current) {
        is SosState.Holding -> {
            val countdownStart = current.startedAt + holdMillis
            if (now < countdownStart) {
                current
            } else {
                // Se il tick è in ritardo, il countdown parte dal momento giusto, non da
                // adesso: il tempo regalato all'anziano sarebbe tempo perso per l'SOS.
                advance(SosState.Counting(countdownStart, countdownStart + countdownMillis), now)
            }
        }

        is SosState.Counting -> if (now >= current.deadline) SosState.Triggered(now) else current

        else -> current
    }

    companion object {
        const val HOLD_MILLIS: Long = 2_000L
        const val COUNTDOWN_MILLIS: Long = 3_000L
    }
}
