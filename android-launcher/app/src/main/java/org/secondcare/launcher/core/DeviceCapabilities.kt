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
) {
    /** Chiamata diretta: serve telefono, SIM pronta e permesso `CALL_PHONE`. */
    val canCallDirectly: Boolean
        get() = hasTelephony && hasSim && canPlaceCalls
}
