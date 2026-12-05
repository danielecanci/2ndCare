package org.secondcare.launcher.kiosk

/** Azione che il servizio deve eseguire sul player audio. */
enum class HearingBoostAction {
    NONE,
    START,
    STOP,
}

/**
 * Decide quando il rinforzo suoneria deve partire e fermarsi.
 *
 * È una macchina a stati pura, senza `ToneGenerator` né `Handler`: il servizio le passa
 * l'evento di accessibilità e il tempo, e traduce [HearingBoostAction] in chiamate al
 * player. In questo modo i casi difficili da riprodurre sul Fire 7 (notifica a schermo
 * bloccato, transizione in arrivo → risposta, timeout) si verificano su JVM.
 *
 * Il flag del caregiver è un parametro di ogni evento e non uno stato interno: se viene
 * spento mentre la suoneria rinforzata è attiva, il primo evento successivo la ferma.
 */
class HearingBoostController(
    private val safetyTimeoutMillis: Long = DEFAULT_SAFETY_TIMEOUT_MILLIS,
) {

    private var ringingSince: Long? = null
    private var inCall = false
    private var callEndedAt: Long? = null

    /** Vero mentre il segnale acuto è (o dovrebbe essere) in riproduzione. */
    val isRinging: Boolean get() = ringingSince != null

    /** Vero dopo che Linphone ha mostrato una schermata di chiamata attiva. */
    val isInCall: Boolean get() = inCall

    /**
     * Gestisce una schermata `org.linphone.*`.
     *
     * `CallIncomingActivity` avvia il rinforzo; `CallActivity` e il dialer lo fermano.
     * Una schermata `org.linphone.*` diversa da `call.*` viene trattata come fine chiamata:
     * è il caso di `DialerActivity`, che Linphone mostra dopo aver chiuso la chiamata.
     */
    fun onWindowState(enabled: Boolean, className: String?, now: Long): HearingBoostAction {
        if (!enabled) {
            inCall = false
            return stopIfRinging()
        }
        if (!LinphoneScreens.isLinphone(className)) return HearingBoostAction.NONE

        if (LinphoneScreens.isIncomingScreen(className)) {
            inCall = false
            return startIfNeeded(now)
        }

        if (LinphoneScreens.isCallScreen(className)) {
            inCall = true
            return stopIfRinging()
        }

        // Fine chiamata: Linphone può pubblicare subito la notifica di "chiamata persa".
        // Va ignorata, altrimenti il segnale ripartirebbe mentre l'anziano è già in 2ndCare.
        if (inCall) callEndedAt = now
        inCall = false
        return stopIfRinging()
    }

    /**
     * Una notifica di Linphone può arrivare prima della finestra di chiamata, soprattutto
     * a schermo bloccato. Vale solo se non siamo già dentro `CallActivity`: altrimenti
     * sarebbe una notifica della chiamata in corso, non un nuovo squillo.
     */
    fun onNotification(enabled: Boolean, now: Long): HearingBoostAction {
        if (!enabled) return stopIfRinging()
        if (inCall) return HearingBoostAction.NONE

        // Dopo la fine di una chiamata la notifica di "chiamata persa" non è un nuovo
        // squillo. Una chiamata davvero nuova arriva comunque dalla finestra `call.*`.
        val ended = callEndedAt
        if (ended != null && now - ended < NOTIFICATION_COOLDOWN_MILLIS) {
            return HearingBoostAction.NONE
        }

        return startIfNeeded(now)
    }

    /** Ferma il segnale dopo [safetyTimeoutMillis] anche se gli eventi sono andati persi. */
    fun onTimeout(now: Long): HearingBoostAction {
        val since = ringingSince ?: return HearingBoostAction.NONE
        if (now - since < safetyTimeoutMillis) return HearingBoostAction.NONE
        ringingSince = null
        return HearingBoostAction.STOP
    }

    /** La chiamata è finita o l'utente è tornato in 2ndCare. */
    fun reset(): HearingBoostAction {
        inCall = false
        // `callEndedAt` resta: serve a ignorare la notifica di "chiamata persa" che
        // Linphone pubblica subito dopo il rientro in 2ndCare.
        return stopIfRinging()
    }

    private fun startIfNeeded(now: Long): HearingBoostAction {
        if (ringingSince != null) return HearingBoostAction.NONE
        ringingSince = now
        return HearingBoostAction.START
    }

    private fun stopIfRinging(): HearingBoostAction {
        if (ringingSince == null) return HearingBoostAction.NONE
        ringingSince = null
        return HearingBoostAction.STOP
    }

    companion object {
        const val DEFAULT_SAFETY_TIMEOUT_MILLIS = 45_000L

        /** Finestra in cui una notifica Linphone è considerata residuo della chiamata appena finita. */
        const val NOTIFICATION_COOLDOWN_MILLIS = 10_000L
    }
}
