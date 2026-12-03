package org.secondcare.launcher.core

/** Limiti condivisi da UI e dati, in un unico posto per non farli divergere. */
object Limits {
    /**
     * Massimo di contatti nella home: 6 elementi per schermata (AGENTS.md §8) meno la
     * tessera SOS, che occupa sempre il primo slot e non è rimovibile.
     */
    const val MAX_CONTACTS: Int = 5
}
