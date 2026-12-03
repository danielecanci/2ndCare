package org.secondcare.launcher.kiosk

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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

    private var lastLaunchAt = 0L

    private val launcherPackages: Set<String> by lazy {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val installed = packageManager.queryIntentActivities(home, 0)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()
        installed + FIRE_LAUNCHER_PACKAGE
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val foreground = event.packageName?.toString() ?: return

        val elapsed = SystemClock.elapsedRealtime()
        if (lastLaunchAt != 0L && elapsed - lastLaunchAt < LAUNCH_DEBOUNCE_MILLIS) return

        val shouldReturn = HomeGuardPolicy.shouldReturnHome(
            foregroundPackage = foreground,
            ownPackage = packageName,
            launcherPackages = launcherPackages,
            pausedUntil = Graph.preferences.kioskPausedUntil,
            now = System.currentTimeMillis(),
        )
        if (!shouldReturn) return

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

    override fun onInterrupt() {
        // Il servizio non ha operazioni in corso: reagisce solo agli eventi di finestra.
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
