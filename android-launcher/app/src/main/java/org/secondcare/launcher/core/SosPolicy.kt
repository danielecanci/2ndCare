package org.secondcare.launcher.core

/**
 * Regole di accessibilità della sequenza SOS.
 *
 * Con TalkBack (esplorazione tattile) la pressione prolungata non è un gesto affidabile:
 * l'utente deve poter attivare il pulsante con il doppio tap standard e fermarsi al
 * countdown. Senza screen reader la pressione prolungata è la prima barriera contro i
 * tocchi accidentali.
 */
object SosPolicy {

    fun requiresHold(touchExplorationEnabled: Boolean): Boolean = !touchExplorationEnabled
}
