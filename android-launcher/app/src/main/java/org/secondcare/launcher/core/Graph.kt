package org.secondcare.launcher.core

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.secondcare.launcher.data.AppPreferences
import org.secondcare.launcher.data.AppointmentRepository
import org.secondcare.launcher.data.ContactPhotoStore
import org.secondcare.launcher.data.ContactRepository
import org.secondcare.launcher.data.MedicationRepository
import org.secondcare.launcher.service.ReminderScheduler
import java.io.File

/**
 * Dependency injection manuale (AGENTS.md §7): niente Hilt, niente Dagger.
 *
 * Un solo punto di composizione, inizializzato da [org.secondcare.launcher.SecondCareApp].
 * Se serve un repository, un client di rete o un orologio, si aggiunge qui — non come
 * parametro costruttore sparso nelle Activity.
 */
object Graph {

    private var appContext: Context? = null

    /**
     * Scope di processo: sopravvive alla ricreazione delle Activity e muore con il processo.
     * `SupervisorJob` evita che il fallimento di un job annulli gli altri.
     */
    val appScope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    val context: Context
        get() = checkNotNull(appContext) {
            "Graph non inizializzato: chiamare Graph.init() in Application.onCreate()"
        }

    /**
     * Rubrica condivisa da tutte le schermate. `lazy` e non `val` diretto perché
     * `context` è disponibile solo dopo [init].
     */
    val contactRepository: ContactRepository by lazy {
        ContactRepository(File(context.filesDir, CONTACTS_DIRECTORY))
    }

    /** Foto dei contatti: file separati, così la rubrica resta piccola e leggibile. */
    val contactPhotoStore: ContactPhotoStore by lazy {
        ContactPhotoStore(File(context.filesDir, PHOTOS_DIRECTORY))
    }

    val preferences: AppPreferences by lazy {
        AppPreferences(context)
    }

    /**
     * Promemoria medicina. File dedicato `medications.json`, separato dagli appuntamenti:
     * un formato corrotto non deve rendere muti entrambi i tipi di allarme.
     */
    val medicationRepository: MedicationRepository by lazy {
        MedicationRepository(File(context.filesDir, REMINDERS_DIRECTORY))
    }

    val appointmentRepository: AppointmentRepository by lazy {
        AppointmentRepository(File(context.filesDir, REMINDERS_DIRECTORY))
    }

    val reminderScheduler: ReminderScheduler by lazy {
        ReminderScheduler(context)
    }

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private const val CONTACTS_DIRECTORY = "contacts"
    private const val PHOTOS_DIRECTORY = "contact_photos"
    private const val REMINDERS_DIRECTORY = "reminders"
}
