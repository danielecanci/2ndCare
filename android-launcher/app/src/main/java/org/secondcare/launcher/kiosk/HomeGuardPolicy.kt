package org.secondcare.launcher.kiosk

/**
 * Decide se Home Guard deve riportare 2ndCare in primo piano.
 *
 * La logica è pura e testabile: il servizio di accessibilità passa il package osservato,
 * l'elenco dei launcher e la scadenza della pausa. Non dipende da Android.
 */
object HomeGuardPolicy {

    fun shouldReturnHome(
        foregroundPackage: String?,
        ownPackage: String,
        launcherPackages: Set<String>,
        pausedUntil: Long,
        now: Long,
    ): Boolean {
        if (foregroundPackage == null || foregroundPackage == ownPackage) return false
        if (foregroundPackage !in launcherPackages) return false
        return pausedUntil <= now
    }
}
