package org.secondcare.launcher.kiosk

import android.content.Context
import android.os.Build

/**
 * Chiude la tendina delle notifiche e i pannelli di sistema.
 *
 * Non esiste un'API pubblica per farlo. Su API 21-30 `StatusBarManager.collapsePanels()`
 * è raggiungibile via reflection e richiede il permesso **normale** `EXPAND_STATUS_BAR`:
 * nessun prompt, nessun accesso a dati. Da Android 12 le API nascoste sono limitate e la
 * chiamata può fallire: in quel caso non facciamo nulla, perché la home resta davanti.
 */
object SystemPanels {

    private const val STATUS_BAR_SERVICE = "statusbar"
    private const val COLLAPSE_PANELS = "collapsePanels"

    fun collapse(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return

        try {
            val manager = context.getSystemService(STATUS_BAR_SERVICE) ?: return
            manager.javaClass.getMethod(COLLAPSE_PANELS).invoke(manager)
        } catch (e: ReflectiveOperationException) {
            // API nascosta assente o bloccata: la home resta comunque in primo piano.
        } catch (e: RuntimeException) {
            // Servizio di sistema non disponibile: stesso comportamento.
        }
    }
}
