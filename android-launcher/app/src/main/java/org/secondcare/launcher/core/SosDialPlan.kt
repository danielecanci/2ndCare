package org.secondcare.launcher.core

import org.secondcare.launcher.domain.Contact

/**
 * Cosa fare quando bisogna comporre un numero: il countdown SOS è arrivato a zero oppure
 * l'anziano ha toccato un contatto della home.
 *
 * A ready SIM takes precedence over Wi-Fi. Without one, a configured SIP address can
 * be handed to the supported client only when a network and the client are available.
 * Otherwise the phone number remains visible for someone nearby to use.
 */
sealed interface SosDialPlan {

    val contactName: String

    val phoneNumber: String

    data class Call(
        override val contactName: String,
        override val phoneNumber: String,
    ) : SosDialPlan

    data class Dial(
        override val contactName: String,
        override val phoneNumber: String,
    ) : SosDialPlan

    data class WifiCall(
        override val contactName: String,
        override val phoneNumber: String,
        val uri: String,
    ) : SosDialPlan

    data class ShowNumber(
        override val contactName: String,
        override val phoneNumber: String,
    ) : SosDialPlan

    companion object {
        /**
         * `null` quando non c'è un contatto chiamabile: la UI mostra un messaggio, non
         * costruisce un intent con un numero vuoto.
         */
        fun forContact(contact: Contact?, capabilities: DeviceCapabilities): SosDialPlan? {
            if (contact == null || !contact.isComplete) return null
            val number = contact.phoneNumber.trim()
            if (number.isEmpty()) return null
            val name = contact.name.trim()
            val wifiUri = contact.wifiCallUri?.trim()
            return when {
                capabilities.canCallDirectly -> Call(name, number)
                capabilities.hasSim && capabilities.canOpenDialer -> Dial(name, number)
                !capabilities.hasSim && wifiUri != null && WifiCallAddress.isValid(wifiUri) &&
                    capabilities.hasNetwork && capabilities.hasWifiCallApp -> WifiCall(name, number, wifiUri)
                else -> ShowNumber(name, number)
            }
        }

        /**
         * Piano per un tocco normale su un contatto: mai [Call] (non è un'emergenza e non
         * vogliamo chiedere `CALL_PHONE`), ma nemmeno il dialer su un tablet senza
         * telefonia, dove `tel:` finirebbe in Skype.
         */
        fun forContactTap(contact: Contact?, capabilities: DeviceCapabilities): SosDialPlan? =
            forContact(contact, capabilities.copy(canPlaceCalls = false))
    }
}
