package org.secondcare.launcher.core

import org.secondcare.launcher.domain.Contact

/**
 * Cosa fare quando bisogna comporre un numero: il countdown SOS è arrivato a zero oppure
 * l'anziano ha toccato un contatto della home.
 *
 * L'ordine è deliberato:
 * 1. [Call] se il dispositivo può chiamare davvero (telefono + SIM + permesso): è l'unico
 *    caso in cui l'anziano non deve fare altro che aspettare;
 * 2. [Dial] se il dispositivo ha un modulo telefonico e un'app che gestisce `tel:`: apre
 *    il numero, ma l'ultimo tocco resta a chi ha il telefono in mano. Un tablet Wi-Fi non
 *    deve aprire Skype solo perché si registra su `tel:`;
 * 3. [ShowNumber] se manca il modulo telefonico o il dialer: nome e numero restano
 *    visibili in grande, così una persona accanto può comporre.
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
            return when {
                capabilities.canCallDirectly -> Call(name, number)
                capabilities.canOpenDialer -> Dial(name, number)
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
