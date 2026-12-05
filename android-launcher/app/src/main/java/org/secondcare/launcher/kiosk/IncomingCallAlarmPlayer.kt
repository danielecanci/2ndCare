package org.secondcare.launcher.kiosk

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import org.secondcare.launcher.core.CallAudio

/**
 * Segnale acuto per l'ipoacusia: usa [AudioManager.STREAM_ALARM] al massimo volume.
 *
 * Su Fire OS 5 i file delle suonerie di sistema spesso mancano e il volume della suoneria
 * è basso. Un [ToneGenerator] sul canale sveglia non dipende da quei file e passa sopra
 * il resto dell'audio. Il tono viene ripetuto perché un singolo beep è facile da perdere
 * in una stanza rumorosa; il timeout vero e proprio è nel servizio, che ferma anche lo
 * stato puro [HearingBoostController].
 */
class IncomingCallAlarmPlayer(private val context: Context) {

    private val handler = Handler(Looper.getMainLooper())
    private var toneGenerator: ToneGenerator? = null
    private var playing = false

    private val repeatTone = object : Runnable {
        override fun run() {
            if (!playing) return
            playTone()
            handler.postDelayed(this, REPEAT_MILLIS)
        }
    }

    /**
     * Il tono di emergenza CDMA non è supportato da tutti i codec audio: se il device lo
     * rifiuta si ripiega sul classico squillo, che è comunque acuto e riconoscibile.
     */
    private fun playTone() {
        val generator = toneGenerator ?: return
        val started = try {
            generator.startTone(PRIMARY_TONE, TONE_MILLIS)
        } catch (e: RuntimeException) {
            false
        }
        if (started) return
        try {
            generator.startTone(FALLBACK_TONE, TONE_MILLIS)
        } catch (e: RuntimeException) {
            // L'audio è occupato: il ciclo successivo riproverà.
        }
    }

    /**
     * Avvia il segnale; una seconda chiamata mentre suona non crea un secondo tono.
     *
     * @return `false` se l'audio non è disponibile: il servizio deve saperlo per non
     *   lasciare lo stato "in squillo" acceso fino al timeout.
     */
    fun start(): Boolean {
        if (playing) return true
        CallAudio.raiseForHearingBoost(context)

        val generator = try {
            ToneGenerator(AudioManager.STREAM_ALARM, TONE_VOLUME)
        } catch (e: RuntimeException) {
            null
        }
        if (generator == null) return false

        toneGenerator = generator
        playing = true
        repeatTone.run()
        return true
    }

    /** Ferma subito tono e ripetizione. Sicuro da chiamare più volte. */
    fun stop() {
        playing = false
        handler.removeCallbacks(repeatTone)
        releaseGenerator()
    }

    private fun releaseGenerator() {
        val generator = toneGenerator ?: return
        toneGenerator = null
        try {
            generator.stopTone()
        } catch (e: RuntimeException) {
            // Il tono potrebbe non essere partito: il rilascio resta obbligatorio.
        }
        try {
            generator.release()
        } catch (e: RuntimeException) {
            // Rilascio best effort: non deve mai far cadere il servizio.
        }
    }

    private companion object {
        const val PRIMARY_TONE = ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK
        const val FALLBACK_TONE = ToneGenerator.TONE_SUP_RINGTONE
        const val TONE_VOLUME = 100
        const val TONE_MILLIS = 1_000
        const val REPEAT_MILLIS = 1_500L
    }
}
