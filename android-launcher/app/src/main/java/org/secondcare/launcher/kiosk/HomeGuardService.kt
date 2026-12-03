package org.secondcare.launcher.kiosk

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import org.secondcare.launcher.core.Graph
import org.secondcare.launcher.ui.HomeActivity

/**
 * Riporta 2ndCare in primo piano quando compare un launcher di sistema.
 *
 * Su Fire OS 5 il launcher Amazon è protetto: `pm disable-user` e `pm hide` falliscono
 * anche da ADB, e `pm set-home-activity` non esiste su API 22. L'unico modo senza root è
 * un servizio di accessibilità che osserva solo il package in primo piano.
 *
 * Privacy: `canRetrieveWindowContent` è `false` nel file `res/xml/home_guard_service.xml`.
 * Il servizio non legge testo, non registra schermate e non fa rete.
 */
class HomeGuardService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())

    private var lastLaunchAt = 0L
    private var lastForegroundPackage: String? = null
    private var pauseCheckScheduled = false

    private val launcherPackages: Set<String> by lazy {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val installed = packageManager.queryIntentActivities(home, 0)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()
        installed + FIRE_LAUNCHER_PACKAGE
    }

    /**
     * Alla scadenza della pausa non arriva un nuovo evento di finestra: se il tablet è
     * rimasto sul launcher, senza questo controllo resterebbe lì finché qualcuno non
     * preme Home. Il messaggio è uno solo e non tiene sveglio il dispositivo.
     */
    private val resumeAfterPause = Runnable {
        pauseCheckScheduled = false
        val foreground = lastForegroundPackage ?: return@Runnable
        if (shouldReturnHome(foreground)) launchHome()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val foreground = event.packageName?.toString() ?: return
        lastForegroundPackage = foreground

        if (foreground == packageName) {
            cancelPauseCheck()
            return
        }

        if (shouldReturnHome(foreground)) {
            launchHome()
        } else {
            schedulePauseCheck(foreground)
        }
    }

    override fun onInterrupt() {
        // Il servizio non ha operazioni in corso: reagisce solo agli eventi di finestra.
    }

    override fun onDestroy() {
        cancelPauseCheck()
        super.onDestroy()
    }

    private fun shouldReturnHome(foreground: String): Boolean =
        HomeGuardPolicy.shouldReturnHome(
            foregroundPackage = foreground,
            ownPackage = packageName,
            launcherPackages = launcherPackages,
            pausedUntil = Graph.preferences.kioskPausedUntil,
            now = System.currentTimeMillis(),
        )

    private fun launchHome() {
        val elapsed = SystemClock.elapsedRealtime()
        if (lastLaunchAt != 0L && elapsed - lastLaunchAt < LAUNCH_DEBOUNCE_MILLIS) return
        lastLaunchAt = elapsed

        val intent = Intent(this, HomeActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            // La home non è disponibile: il prossimo evento di finestra riproverà.
        } catch (e: SecurityException) {
            // Avvio negato dal sistema: non c'è nulla da fare da qui.
        }
    }

    private fun schedulePauseCheck(foreground: String) {
        if (pauseCheckScheduled || foreground !in launcherPackages) return
        val pausedUntil = Graph.preferences.kioskPausedUntil
        val remaining = pausedUntil - System.currentTimeMillis()
        if (remaining <= 0L) return
        pauseCheckScheduled = true
        handler.postDelayed(resumeAfterPause, remaining)
    }

    private fun cancelPauseCheck() {
        pauseCheckScheduled = false
        handler.removeCallbacks(resumeAfterPause)
    }

    companion object {
        /** Durata dell'uscita temporanea del caregiver. */
        const val PAUSE_MILLIS = 5 * 60 * 1000L

        private const val FIRE_LAUNCHER_PACKAGE = "com.amazon.firelauncher"
        private const val LAUNCH_DEBOUNCE_MILLIS = 500L

        /** Vero se il servizio è elencato tra i servizi di accessibilità attivi. */
        fun isEnabled(context: Context): Boolean {
            val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
                ?: return false
            val expected = ComponentName(context, HomeGuardService::class.java)
            return manager
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any { info ->
                    val service = info.resolveInfo?.serviceInfo ?: return@any false
                    service.packageName == expected.packageName && service.name == expected.className
                }
        }
    }
}
