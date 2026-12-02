package org.secondcare.launcher.domain

/**
 * Scelta del contatto da chiamare con l'SOS.
 *
 * Il caregiver può indicare una o più persone in ordine di preferenza (id salvati in
 * `AppPreferences.emergencyContactIds`). Se nessuna di quelle esiste più, l'SOS non deve
 * restare muto: usa il primo contatto completo della rubrica. Meglio chiamare il figlio
 * sbagliato che nessuno.
 */
object EmergencyContacts {

    /** Primo contatto chiamabile: preferiti in ordine, poi il resto della rubrica. */
    fun resolve(contacts: List<Contact>, preferredIds: List<String>): Contact? =
        ordered(contacts, preferredIds).firstOrNull()

    /**
     * Tutti i contatti chiamabili, con i preferiti davanti e nello stesso ordine scelto
     * dal caregiver. Gli id sconosciuti, vuoti o duplicati vengono ignorati.
     */
    fun ordered(contacts: List<Contact>, preferredIds: List<String>): List<Contact> {
        val complete = contacts.filter { it.isComplete }
        val byId = complete.associateBy { it.id }
        val preferred = preferredIds.mapNotNull { byId[it] }.distinctBy { it.id }
        val chosen = preferred.mapTo(HashSet()) { it.id }
        return preferred + complete.filterNot { it.id in chosen }
    }
}
