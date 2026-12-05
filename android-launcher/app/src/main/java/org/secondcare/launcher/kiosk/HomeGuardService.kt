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
 * Riporta 2ndCare in primo piano quando compare un launcher di sistema e gestisce il
 * ritorno a fine chiamata Linphone.
 *
 * Su Fire OS 5 il launcher Amazon è protetto: `pm disable-user` e `pm hide` falliscono
 * anche da ADB, e `pm set-home-activity` non esiste su API 22. L'unico modo senza root è
 * un servizio di accessibilità che osserva solo il package in primo piano.
 *
 * Dalla PR #14 il servizio segue anche `org.linphone`: a fine chiamata il client resta
 * bloccato su `DialerActivity`, quindi 2ndCare lo riporta davanti dopo un breve debounce.
 * Con il flag "Rinforzo suoneria per ipoacusia" attivo, lo stesso flusso avvia un segnale
 * acuto sul canale sveglia e lo ferma appena la chiamata viene risposta o termina.
 *
 * Privacy: `canRetrieveWindowContent` è `false` nel file `res/xml/home_guard_service.xml`.
 * Il servizio non legge testo, non registra schermate e non fa rete.
 */
class HomeGuardService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())

    private var lastLaunchAt = 0L
    private var lastForegroundPackage: String? = null
    private var pauseCheckScheduled = false
    private var exemptActivityInForeground = false

    private val postCallNavigator = PostCallNavigator()
    private val hearingBoost = HearingBoostController()
    private val alarmPlayer by lazy { IncomingCallAlarmPlayer(this) }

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

    /** Ritorno a 2ndCare dopo la fine di una chiamata Linphone. */
    private val returnAfterCall = Runnable {
        val now = System.currentTimeMillis()
        if (isCaregiverPaused(now)) {
            postCallNavigator.reset()
            return@Runnable
        }
        if (postCallNavigator.onTimer(now)) launchHome()
    }

    /** Rete di sicurezza: nessun segnale acuto può durare più del timeout. */
    private val hearingBoostTimeout = Runnable {
        if (hearingBoost.onTimeout(System.currentTimeMillis()) == HearingBoostAction.STOP) {
            stopAlarm()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val current = event ?: return
        val foreground = current.packageName?.toString() ?: return
        when (current.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ->
                onWindowStateChanged(foreground, current.className?.toString())

            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED ->
                onNotification(foreground)

            else -> Unit
        }
    }

    private fun onWindowStateChanged(foreground: String, className: String?) {
        val now = System.currentTimeMillis()
        lastForegroundPackage = foreground

        if (foreground == packageName) {
            // L'allarme è una schermata di 2ndCare ma il kiosk non deve coprirla.
            // Un evento senza className non deve cancellare un'esenzione già stabilita.
            if (className != null) {
                exemptActivityInForeground = KioskExemptions.isExempt(className)
            }
            cancelPauseCheck()
            resetCallTracking()
            return
        }

        exemptActivityInForeground = false

        if (foreground == LinphoneScreens.PACKAGE) {
            onLinphoneWindow(className, now)
            return
        }

        if (shouldReturnHome(foreground)) {
            launchHome()
        } else {
            schedulePauseCheck(foreground)
        }
    }

    /**
     * Linphone può notificare una chiamata in arrivo prima di mostrare la finestra,
     * soprattutto a schermo bloccato. Il flag del caregiver decide se avviare il segnale;
     * una notifica della chiamata già in corso viene ignorata dal controller.
     */
    private fun onNotification(foreground: String) {
        if (foreground != LinphoneScreens.PACKAGE) return
        applyHearingBoost(hearingBoost.onNotification(preferences.hearingBoostEnabled, System.currentTimeMillis()))
    }

    private fun onLinphoneWindow(className: String?, now: Long) {
        applyHearingBoost(hearingBoost.onWindowState(preferences.hearingBoostEnabled, className, now))

        val paused = isCaregiverPaused(now)
        when (val decision = postCallNavigator.onWindowState(className, paused, now)) {
            is PostCallDecision.InCall -> cancelReturnAfterCall()

            is PostCallDecision.ReturnHomeAfter -> {
                handler.removeCallbacks(returnAfterCall)
                handler.postDelayed(returnAfterCall, decision.delayMillis)
            }

            PostCallDecision.None -> {
                // Durante la pausa caregiver nessun ritorno deve restare in coda.
                if (paused) cancelReturnAfterCall()
            }
        }
    }

    private fun applyHearingBoost(action: HearingBoostAction) {
        when (action) {
            HearingBoostAction.START -> startAlarm()
            HearingBoostAction.STOP -> stopAlarm()
            HearingBoostAction.NONE -> Unit
        }
    }

    private fun startAlarm() {
        if (!alarmPlayer.start()) {
            // Audio non disponibile: non lasciare lo stato "in squillo" acceso per 45 s.
            hearingBoost.reset()
            return
        }
        handler.removeCallbacks(hearingBoostTimeout)
        handler.postDelayed(hearingBoostTimeout, HearingBoostController.DEFAULT_SAFETY_TIMEOUT_MILLIS)
    }

    private fun stopAlarm() {
        handler.removeCallbacks(hearingBoostTimeout)
        alarmPlayer.stop()
    }

    private fun resetCallTracking() {
        postCallNavigator.reset()
        hearingBoost.reset()
        cancelReturnAfterCall()
        stopAlarm()
    }

    private fun cancelReturnAfterCall() {
        handler.removeCallbacks(returnAfterCall)
    }

    override fun onInterrupt() {
        // Il servizio non ha operazioni in corso: reagisce solo agli eventi di finestra.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        // Disattivazione da Accessibilità: nessun tono deve sopravvivere al servizio.
        postCallNavigator.reset()
        hearingBoost.reset()
        cancelReturnAfterCall()
        handler.removeCallbacks(hearingBoostTimeout)
        stopAlarm()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cancelPauseCheck()
        cancelReturnAfterCall()
        handler.removeCallbacks(hearingBoostTimeout)
        postCallNavigator.reset()
        hearingBoost.reset()
        alarmPlayer.stop()
        super.onDestroy()
    }

    private fun shouldReturnHome(foreground: String): Boolean =
        HomeGuardPolicy.shouldReturnHome(
            foregroundPackage = foreground,
            ownPackage = packageName,
            launcherPackages = launcherPackages,
            pausedUntil = preferences.kioskPausedUntil,
            now = System.currentTimeMillis(),
        )

    private fun isCaregiverPaused(now: Long): Boolean = preferences.kioskPausedUntil > now

    private val preferences get() = Graph.preferences

    private fun launchHome() {
        // Whitelist esplicita: un allarme attivo non va mai coperto dalla home.
        if (exemptActivityInForeground) return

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
        val pausedUntil = preferences.kioskPausedUntil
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
