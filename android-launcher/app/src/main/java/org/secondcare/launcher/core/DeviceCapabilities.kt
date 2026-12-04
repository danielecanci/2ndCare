package org.secondcare.launcher.core

/**
 * Cosa può fare davvero il dispositivo, non cosa dichiara il manifest.
 *
 * Il Fire 7 non ha modulo telefonico: `hasTelephony` e `hasSim` sono `false` e non esiste
 * un dialer di sistema. La stessa app deve restare utile anche lì, mostrando il numero in
 * grande invece di chiudersi con "app non disponibile".
 */
data class DeviceCapabilities(
    val hasTelephony: Boolean,
    val hasSim: Boolean,
    val canPlaceCalls: Boolean,
    val hasDialer: Boolean,
    val hasNetwork: Boolean = false,
    val hasWifiCallApp: Boolean = false,
) {
    /** Chiamata diretta: serve telefono, SIM pronta e permesso `CALL_PHONE`. */
    val canCallDirectly: Boolean
        get() = hasTelephony && hasSim && canPlaceCalls

    /**
     * Il dialer va aperto **solo** se il dispositivo ha davvero un modulo telefonico.
     *
     * Su Fire OS 5 senza telefono `resolveActivity(ACTION_DIAL)` trova comunque Skype,
     * registrato su `tel:` ma dismesso: apre il login Microsoft e blocca l'anziano.
     * `hasDialer` da solo non basta a distinguere un telefono da un tablet Wi-Fi.
     */
    val canOpenDialer: Boolean
        get() = hasTelephony && hasDialer
}
