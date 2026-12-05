package org.secondcare.launcher.kiosk

/**
 * Esito dell'osservazione di una schermata Linphone.
 *
 * La macchina a stati non avvia Activity né usa timer: il servizio di accessibilità
 * traduce [ReturnHomeAfter] in un `Handler.postDelayed`, così la logica resta pura e
 * verificabile su JVM.
 */
sealed interface PostCallDecision {

    data object None : PostCallDecision

    /** Linphone è su una schermata di chiamata: nessun ritorno alla home. */
    data object InCall : PostCallDecision

    /** La chiamata è finita: tornare a 2ndCare dopo il debounce indicato. */
    data class ReturnHomeAfter(val delayMillis: Long) : PostCallDecision
}

/**
 * Riconosce la fine di una chiamata Linphone e decide quando riportare 2ndCare davanti.
 *
 * Sul Fire 7, quando l'interlocutore chiude, Linphone passa da `CallActivity` a
 * `DialerActivity` e resta lì. Il ritorno alla home non può essere immediato: durante la
 * transizione `CallIncomingActivity` → `CallActivity` compaiono per un attimo schermate
 * diverse, e un rientro troppo aggressivo interromperebbe la chiamata. Per questo il
 * ritorno è ritardato di [debounceMillis] e viene annullato se ricompare `call.*`.
 *
 * Una chiamata avviata manualmente dal dialer Linphone (senza passare da una schermata
 * `call.*`) non fa scattare il ritorno: 2ndCare non deve impadronirsi del tablet se il
 * caregiver sta usando il client.
 */
class PostCallNavigator(private val debounceMillis: Long = DEFAULT_DEBOUNCE_MILLIS) {

    private var inLinphoneCall = false
    private var returnAt: Long? = null

    /** Vero tra una schermata `org.linphone.call.*` e la successiva schermata non di chiamata. */
    val isInCall: Boolean get() = inLinphoneCall

    /**
     * Osserva una schermata `org.linphone.*`.
     *
     * @param paused vero se il caregiver ha attivato l'uscita temporanea: in quel caso
     *   un rientro già programmato viene annullato e non se ne programma uno nuovo.
     */
    fun onWindowState(className: String?, paused: Boolean, now: Long): PostCallDecision {
        // La pausa caregiver annulla un rientro già programmato, ma non fa perdere lo
        // stato "in chiamata": se la pausa scade durante la conversazione, il ritorno
        // può ancora avvenire alla fine.
        if (paused) returnAt = null
        if (!LinphoneScreens.isLinphone(className)) return PostCallDecision.None

        if (LinphoneScreens.isCallScreen(className)) {
            inLinphoneCall = true
            returnAt = null
            return PostCallDecision.InCall
        }

        if (!inLinphoneCall) return PostCallDecision.None

        inLinphoneCall = false
        if (paused) return PostCallDecision.None

        returnAt = now + debounceMillis
        return PostCallDecision.ReturnHomeAfter(debounceMillis)
    }

    /**
     * Vero quando il debounce è scaduto e il servizio deve riaprire la home.
     * Un secondo evento non di chiamata non sposta la scadenza già fissata.
     */
    fun onTimer(now: Long): Boolean {
        val due = returnAt ?: return false
        if (now < due) return false
        returnAt = null
        return true
    }

    /** Azzera lo stato: rientro in 2ndCare, pausa caregiver o servizio ricreato. */
    fun reset() {
        inLinphoneCall = false
        returnAt = null
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MILLIS = 300L
    }
}
