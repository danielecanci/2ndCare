package org.secondcare.launcher.core

/** Limiti condivisi da UI e dati, in un unico posto per non farli divergere. */
object Limits {
    /** Massimo di contatti nella schermata dell'anziano (AGENTS.md §8: ≤ 6 elementi). */
    const val MAX_CONTACTS: Int = 6
}
