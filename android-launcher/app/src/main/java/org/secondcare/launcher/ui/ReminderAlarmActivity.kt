package org.secondcare.launcher.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.secondcare.launcher.R
import org.secondcare.launcher.core.Graph
import org.secondcare.launcher.core.ReminderAlarmPolicy
import org.secondcare.launcher.databinding.ActivityReminderAlarmBinding
import org.secondcare.launcher.domain.ReminderAlarmRequest
import org.secondcare.launcher.domain.ReminderKind
import org.secondcare.launcher.kiosk.IncomingCallAlarmPlayer
import org.secondcare.launcher.service.ReminderAlarmIntents

/**
 * Schermata di allarme a tutto schermo, sopra il blocco, per medicine e appuntamenti.
 *
 * Su Fire OS 5 (API 22) l'apertura sopra il keyguard usa i flag legacy; da API 27 si
 * aggiungono anche le API pubbliche `setShowWhenLocked` / `setTurnScreenOn`. Il testo è
 * grande, il contrasto alto e l'unica azione è "HO FATTO".
 *
 * Se l'anziano non preme entro due minuti, il suono tace e l'allarme viene riproposto dopo
 * cinque minuti, fino a tre volte. Il `Back` non spegne l'allarme: lo rimanda, come il
 * timeout.
 */
class ReminderAlarmActivity : AppCompatActivity() {

    private lateinit var binding: ActivityReminderAlarmBinding
    private val handler = Handler(Looper.getMainLooper())
    private val alarmPlayer by lazy { IncomingCallAlarmPlayer(this) }

    private var currentRequest: ReminderAlarmRequest? = null
    private var textToSpeech: TextToSpeech? = null
    private var speechText: String? = null

    private val timeout = Runnable { dismissWithoutDone() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityReminderAlarmBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyLockScreenFlags()
        binding.alarmDone.setOnClickListener { confirmAndClose() }
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    dismissWithoutDone()
                }
            },
        )

        val request = ReminderAlarmIntents.read(intent)
        if (request == null) {
            finish()
            return
        }
        show(request)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val request = ReminderAlarmIntents.read(intent) ?: return
        // Un secondo allarme mentre il primo è aperto: il motore vocale precedente
        // va chiuso, altrimenti resta allocato fino alla distruzione dell'Activity.
        releaseSpeech()
        show(request)
    }

    private fun show(request: ReminderAlarmRequest) {
        handler.removeCallbacks(timeout)
        currentRequest = request
        binding.alarmDone.isEnabled = true
        render(request)
        startFeedback(request)
        handler.postDelayed(timeout, ReminderAlarmPolicy.TIMEOUT_MILLIS)
    }

    private fun render(request: ReminderAlarmRequest) {
        val isMedication = request.kind == ReminderKind.MEDICATION
        binding.alarmRoot.setBackgroundColor(
            ContextCompat.getColor(
                this,
                if (isMedication) R.color.alarm_medication else R.color.alarm_appointment,
            ),
        )
        binding.alarmBadge.setText(
            if (isMedication) R.string.alarm_medication_header else R.string.alarm_appointment_header,
        )
        binding.alarmMessage.setText(
            if (isMedication) R.string.alarm_medication_message else R.string.alarm_appointment_message,
        )
        binding.alarmTitle.text = request.title

        val time = ReminderTexts.time(request.hour, request.minute)
        binding.alarmDetail.text = if (isMedication) {
            val days = if (request.daysOfWeek.isEmpty()) {
                getString(R.string.reminder_every_day)
            } else {
                ReminderTexts.daysSummary(this, request.daysOfWeek)
            }
            getString(R.string.reminder_days_at_time, days, time)
        } else {
            getString(
                R.string.alarm_appointment_detail,
                ReminderTexts.date(this, request.year, request.month, request.dayOfMonth),
                time,
            )
        }
    }

    private fun startFeedback(request: ReminderAlarmRequest) {
        if (request.highVolumeAlarm) {
            // Tono sul canale sveglia al 100%, lo stesso della chiamata in arrivo.
            alarmPlayer.start()
        }
        initSpeech(speechFor(request))
    }

    private fun speechFor(request: ReminderAlarmRequest): String = when (request.kind) {
        ReminderKind.MEDICATION -> getString(R.string.alarm_medication_speech, request.title)
        ReminderKind.APPOINTMENT -> getString(
            R.string.alarm_appointment_speech,
            request.title,
            ReminderTexts.date(this, request.year, request.month, request.dayOfMonth),
            ReminderTexts.time(request.hour, request.minute),
        )
    }

    /**
     * Su Fire OS 5 il motore TTS o la voce italiana possono mancare. In quel caso
     * l'allarme resta visibile e silenzioso: non deve mai andare in crash.
     */
    private fun initSpeech(text: String) {
        speechText = text
        val engine = try {
            TextToSpeech(applicationContext, TextToSpeech.OnInitListener { status ->
                onSpeechInitialized(status)
            })
        } catch (e: RuntimeException) {
            null
        }
        textToSpeech = engine
        if (engine == null) speechText = null
    }

    private fun onSpeechInitialized(status: Int) {
        val engine = textToSpeech ?: return
        if (status != TextToSpeech.SUCCESS) {
            speechText = null
            return
        }

        val languageResult = try {
            engine.setLanguage(ReminderTexts.appLocale(this))
        } catch (e: RuntimeException) {
            TextToSpeech.LANG_NOT_SUPPORTED
        }
        if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
            languageResult == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            speechText = null
            return
        }

        val text = speechText ?: return
        try {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID)
        } catch (e: RuntimeException) {
            speechText = null
        }
    }

    private fun confirmAndClose() {
        val request = currentRequest ?: return
        binding.alarmDone.isEnabled = false
        stopFeedback()

        if (request.isTest) {
            finish()
            return
        }

        if (request.kind == ReminderKind.APPOINTMENT) {
            lifecycleScope.launch {
                Graph.appointmentRepository.markCompleted(request.id)
                Graph.reminderScheduler.cancelAppointment(request.id)
                finish()
            }
        } else {
            lifecycleScope.launch {
                val stored = Graph.medicationRepository.refresh().valueOrNull()
                val reminder = stored?.firstOrNull { it.id == request.id }
                if (reminder != null && reminder.enabled) {
                    Graph.reminderScheduler.scheduleMedication(reminder)
                }
                finish()
            }
        }
    }

    private fun dismissWithoutDone() {
        val request = currentRequest ?: return
        if (request.isTest) {
            finish()
            return
        }

        stopFeedback()
        val nextAttempt = ReminderAlarmPolicy.nextSnoozeAttempt(request.snoozeAttempt)
        if (nextAttempt != null) {
            Graph.reminderScheduler.scheduleSnooze(
                request = request.copy(snoozeAttempt = nextAttempt),
                triggerAtMillis = System.currentTimeMillis() + ReminderAlarmPolicy.SNOOZE_DELAY_MILLIS,
            )
        }
        finish()
    }

    private fun stopFeedback() {
        handler.removeCallbacks(timeout)
        alarmPlayer.stop()
        val engine = textToSpeech ?: return
        try {
            engine.stop()
        } catch (e: RuntimeException) {
            // Motore già rilasciato dal sistema: non c'è altro da fermare.
            textToSpeech = null
        }
    }

    private fun releaseSpeech() {
        handler.removeCallbacks(timeout)
        alarmPlayer.stop()
        val engine = textToSpeech ?: return
        textToSpeech = null
        speechText = null
        try {
            engine.stop()
        } catch (e: RuntimeException) {
            // Rilascio best effort: la schermata sta comunque per chiudersi.
        }
        try {
            engine.shutdown()
        } catch (e: RuntimeException) {
            // Il motore può essere già stato chiuso dal sistema.
        }
    }

    @Suppress("DEPRECATION")
    private fun applyLockScreenFlags() {
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(timeout)
        releaseSpeech()
        super.onDestroy()
    }

    private companion object {
        const val UTTERANCE_ID = "secondcare-reminder"
    }
}
