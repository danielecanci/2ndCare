package org.secondcare.launcher.data

/**
 * Flag "Rinforzo suoneria per ipoacusia", persistito come booleano.
 *
 * La persistenza reale passa da [Storage], implementata da [AppPreferences] con
 * `SharedPreferences` (ADR-002). L'interfaccia esiste per verificare su JVM il valore
 * iniziale e il salvataggio immediato senza dipendere dal framework Android.
 */
class HearingBoostPreference(private val storage: Storage) {

    var enabled: Boolean
        get() = storage.readBoolean(KEY, false)
        set(value) {
            storage.writeBoolean(KEY, value)
        }

    interface Storage {
        fun readBoolean(key: String, defaultValue: Boolean): Boolean
        fun writeBoolean(key: String, value: Boolean)
    }

    companion object {
        const val KEY = "hearing_boost_enabled"
    }
}
