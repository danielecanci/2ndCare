package org.secondcare.launcher.core

import org.secondcare.launcher.domain.Contact

/**
 * Cosa fare quando il countdown SOS arriva a zero.
 *
 * L'ordine è deliberato:
 * 1. [Call] se il dispositivo può chiamare davvero (telefono + SIM + permesso): è l'unico
 *    caso in cui l'anziano non deve fare altro che aspettare;
 * 2. [Dial] se esiste un'app che gestisce `tel:` (dialer o VoIP): apre il numero, ma
 *    l'ultimo tocco resta a chi ha il telefono in mano;
 * 3. [ShowNumber] se non c'è nessuno dei due: nome e numero restano visibili in grande,
 *    così una persona accanto può comporre.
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
                capabilities.hasDialer -> Dial(name, number)
                else -> ShowNumber(name, number)
            }
        }
    }
}
