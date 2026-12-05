package org.secondcare.launcher.kiosk

/**
 * Riconosce le schermate di Linphone 4.3.1 senza dipendere dal framework Android.
 *
 * L'ispezione sul Fire 7 ha mostrato che durante una chiamata Linphone usa
 * `org.linphone.call.CallActivity` (e `CallIncomingActivity` / `CallOutgoingActivity`
 * nelle fasi di arrivo e uscita), mentre al termine torna a
 * `org.linphone.dialer.DialerActivity`. Il confronto è volutamente per prefisso:
 * il client legacy cambia i nomi delle Activity tra versioni minori e non vogliamo
 * dipendere da una singola classe.
 */
object LinphoneScreens {

    const val PACKAGE = "org.linphone"

    private const val CALL_PREFIX = "org.linphone.call."
    private const val DIALER_ACTIVITY = "org.linphone.dialer.DialerActivity"

    /** Vero per qualsiasi Activity del client SIP. */
    fun isLinphone(className: String?): Boolean =
        className?.startsWith("$PACKAGE.") == true

    /** Vero per le schermate sotto `org.linphone.call.*`. */
    fun isCallScreen(className: String?): Boolean =
        className?.startsWith(CALL_PREFIX) == true

    /** Vero per la schermata di chiamata in arrivo (o un nome che la contiene). */
    fun isIncomingScreen(className: String?): Boolean =
        isLinphone(className) && className?.contains("Incoming", ignoreCase = true) == true

    /** Vero per `CallActivity`, cioè la chiamata attiva o appena risposta. */
    fun isActiveCallScreen(className: String?): Boolean =
        isCallScreen(className) && !isIncomingScreen(className)

    /** Vero per il dialer e per ogni schermata Linphone fuori da `call.*`. */
    fun isNonCallScreen(className: String?): Boolean =
        isLinphone(className) && !isCallScreen(className)

    /** Vero per il dialer che Linphone mostra quando la chiamata è finita. */
    fun isDialerScreen(className: String?): Boolean = className == DIALER_ACTIVITY
}
