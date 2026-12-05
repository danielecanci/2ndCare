package org.secondcare.launcher.core

import android.content.Context
import android.media.AudioManager

/**
 * Alza i flussi audio che contano prima di consegnare una chiamata a un'altra app.
 *
 * L'altoparlante interno del Fire 7 è molto debole in VoIP: il volume di
 * [AudioManager.STREAM_VOICE_CALL] parte basso e un anziano ipoacusico non sente.
 * 2ndCare non può controllare il volume dentro Linphone, ma può lasciare i flussi al
 * massimo prima dell'avvio. Non è una garanzia: Non disturbare o una policy del
 * dispositivo possono negare la modifica e il client può cambiare il volume per conto
 * suo. Per questo il guadagno di riproduzione di Linphone resta la regolazione
 * principale (vedi ADR-005).
 */
object CallAudio {

    /** `true` solo se tutti i flussi sono stati portati al massimo. */
    fun raiseForCall(context: Context): Boolean = raiseStreams(context, CALL_STREAMS)

    /**
     * Porta al massimo anche [AudioManager.STREAM_ALARM], il canale su cui viaggia il
     * rinforzo suoneria. Su Fire OS 5 è spesso l'unico flusso che l'anziano sente davvero:
     * la suoneria di sistema può mancare, la sveglia no.
     */
    fun raiseForHearingBoost(context: Context): Boolean = raiseStreams(context, HEARING_BOOST_STREAMS)

    private fun raiseStreams(context: Context, streams: IntArray): Boolean {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        var allRaised = true
        for (stream in streams) {
            if (!raise(audio, stream)) allRaised = false
        }
        return allRaised
    }

    private fun raise(audio: AudioManager, stream: Int): Boolean = try {
        val max = audio.getStreamMaxVolume(stream)
        if (max <= 0) {
            false
        } else {
            audio.setStreamVolume(stream, max, 0)
            true
        }
    } catch (e: SecurityException) {
        // Non disturbare o una policy del dispositivo possono negare la modifica:
        // la chiamata deve partire comunque.
        false
    } catch (e: IllegalArgumentException) {
        // Flusso assente su questo hardware: si prosegue con gli altri.
        false
    }

    private val CALL_STREAMS = intArrayOf(
        AudioManager.STREAM_VOICE_CALL,
        AudioManager.STREAM_MUSIC,
        AudioManager.STREAM_RING,
    )

    private val HEARING_BOOST_STREAMS = intArrayOf(
        AudioManager.STREAM_ALARM,
        AudioManager.STREAM_MUSIC,
        AudioManager.STREAM_RING,
        AudioManager.STREAM_VOICE_CALL,
    )
}
