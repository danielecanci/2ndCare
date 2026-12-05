package org.secondcare.launcher.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Unico punto di accesso alle preferenze (ADR-002): `SharedPreferences` dietro un wrapper,
 * solo `apply()`, chiavi private.
 *
 * Le chiavi crescono con le funzioni: qui aggiungiamo solo ciò che serve davvero, il resto
 * arriva con gli step che lo usano.
 */
class AppPreferences(context: Context) : HearingBoostPreference.Storage {

    private val preferences: SharedPreferences =
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    /** Rinforzo suoneria: spento di default, si attiva dal caregiver con un tocco. */
    private val hearingBoost = HearingBoostPreference(this)

    var hearingBoostEnabled: Boolean
        get() = hearingBoost.enabled
        set(value) {
            hearingBoost.enabled = value
        }

    override fun readBoolean(key: String, defaultValue: Boolean): Boolean =
        preferences.getBoolean(key, defaultValue)

    override fun writeBoolean(key: String, value: Boolean) {
        preferences.edit().putBoolean(key, value).apply()
    }

    /** `null` finché il caregiver non ha creato un PIN. */
    var pinCredential: PinCredential?
        get() {
            val salt = preferences.getString(KEY_PIN_SALT, null) ?: return null
            val hash = preferences.getString(KEY_PIN_HASH, null) ?: return null
            return PinCredential(saltHex = salt, hashHex = hash)
        }
        set(value) {
            preferences.edit().apply {
                if (value == null) {
                    remove(KEY_PIN_SALT)
                    remove(KEY_PIN_HASH)
                } else {
                    putString(KEY_PIN_SALT, value.saltHex)
                    putString(KEY_PIN_HASH, value.hashHex)
                }
            }.apply()
        }

    /** Timestamp epoch ms fino al quale i tentativi PIN sono bloccati; `0` = libero. */
    var pinLockedUntil: Long
        get() = preferences.getLong(KEY_PIN_LOCKED_UNTIL, 0L)
        set(value) {
            preferences.edit().putLong(KEY_PIN_LOCKED_UNTIL, value).apply()
        }

    /**
     * Id dei contatti di emergenza, in ordine di preferenza. Lista vuota = nessuna scelta
     * esplicita: l'SOS usa il primo contatto completo della rubrica.
     */
    var emergencyContactIds: List<String>
        get() = IdListCodec.decode(preferences.getString(KEY_EMERGENCY_CONTACT_IDS, null))
        set(value) {
            preferences.edit().putString(KEY_EMERGENCY_CONTACT_IDS, IdListCodec.encode(value)).apply()
        }

    /**
     * Timestamp epoch ms fino al quale Home Guard non deve riportare 2ndCare in primo piano.
     * Serve all'uscita temporanea del caregiver; `0` = nessuna pausa.
     */
    var kioskPausedUntil: Long
        get() = preferences.getLong(KEY_KIOSK_PAUSED_UNTIL, 0L)
        set(value) {
            preferences.edit().putLong(KEY_KIOSK_PAUSED_UNTIL, value).apply()
        }

    private companion object {
        const val FILE_NAME = "secondcare_preferences"
        const val KEY_PIN_SALT = "caregiver_pin_salt"
        const val KEY_PIN_HASH = "caregiver_pin_hash"
        const val KEY_PIN_LOCKED_UNTIL = "caregiver_pin_locked_until"
        const val KEY_EMERGENCY_CONTACT_IDS = "emergency_contact_ids"
        const val KEY_KIOSK_PAUSED_UNTIL = "kiosk_paused_until"
    }
}
