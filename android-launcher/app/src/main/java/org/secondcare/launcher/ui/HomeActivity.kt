package org.secondcare.launcher.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.telephony.TelephonyManager
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.LinearLayout
import android.widget.Space
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.secondcare.launcher.R
import org.secondcare.launcher.core.CallAudio
import org.secondcare.launcher.core.DeviceCapabilities
import org.secondcare.launcher.core.Graph
import org.secondcare.launcher.core.Limits
import org.secondcare.launcher.core.Result
import org.secondcare.launcher.core.SosDialPlan
import org.secondcare.launcher.core.SosPolicy
import org.secondcare.launcher.core.SosSequence
import org.secondcare.launcher.core.SosState
import org.secondcare.launcher.core.TapCounter
import org.secondcare.launcher.databinding.ActivityHomeBinding
import org.secondcare.launcher.databinding.ItemContactBinding
import org.secondcare.launcher.databinding.ItemSosBinding
import org.secondcare.launcher.domain.Contact
import org.secondcare.launcher.domain.EmergencyContacts
import org.secondcare.launcher.kiosk.SystemPanels

/**
 * Schermata unica della Fase 1 (AGENTS.md §7, §8).
 *
 * Contiene solo rendering e inoltro di eventi: chi legge salva, chi chiama compone il
 * numero. La griglia mostra al massimo [Limits.MAX_CONTACTS] contatti più la tessera SOS,
 * che occupa sempre il primo slot: sei elementi in tutto.
 *
 * L'accesso caregiver (5 tap nell'angolo in basso a destra) è volutamente invisibile:
 * non ha `contentDescription` e non è raggiungibile da TalkBack, così l'anziano non ci
 * finisce per errore.
 */
class HomeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHomeBinding
    private val photoCache by lazy { PhotoCache(Graph.contactPhotoStore) }
    private val preferences by lazy { Graph.preferences }
    private val cornerTaps = TapCounter()

    /**
     * Con TalkBack la pressione prolungata è un gesto poco affidabile: si usa il doppio
     * tap standard e resta il countdown come conferma (vedi [SosPolicy]).
     */
    private val sosRequiresHold: Boolean by lazy {
        val accessibility = getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        SosPolicy.requiresHold(touchExplorationEnabled = accessibility?.isTouchExplorationEnabled == true)
    }
    private val sosSequence by lazy { SosSequence(requiresHold = sosRequiresHold) }

    private var sosTicker: Job? = null
    private var sosContact: Contact? = null
    private var lastSosSecond = -1
    private var toneGenerator: ToneGenerator? = null
    private var lostWindowFocus = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityHomeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupBackNavigation()
        clearKioskPause()

        binding.cornerEscape.setOnClickListener {
            if (cornerTaps.register(SystemClock.elapsedRealtime())) {
                startActivity(Intent(this, CaregiverActivity::class.java))
            }
        }
        binding.sosCancel.setOnClickListener { cancelSos() }
        binding.sosNumberClose.setOnClickListener { hideNumberOverlay() }

        lifecycleScope.launch {
            val loaded = Graph.contactRepository.refresh()
            if (loaded is Result.Failure) {
                showMessage(R.string.contacts_read_failed)
            }
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                Graph.contactRepository.contacts.collect { contacts -> renderContacts(contacts) }
            }
        }
    }

    // --- Griglia -------------------------------------------------------------

    private fun renderContacts(contacts: List<Contact>) {
        binding.contactGrid.removeAllViews()

        val visible = contacts.take(Limits.MAX_CONTACTS)
        binding.emptyState.isVisible = visible.isEmpty()

        // La tessera SOS è sempre la prima: la griglia non parte mai da un contatto.
        val slots = mutableListOf<View>()
        slots += createSosTile(binding.contactGrid).root
        visible.forEach { contact -> slots += createTile(contact, binding.contactGrid).root }

        slots.chunked(COLUMNS).forEach { row ->
            val rowView = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                )
            }

            row.forEach { slot -> rowView.addView(slot) }

            // Riga dispari: spazio fantasma per non stirare l'ultima tessera.
            if (row.size < COLUMNS) {
                rowView.addView(
                    Space(this),
                    LinearLayout.LayoutParams(0, 0, 1f),
                )
            }
            binding.contactGrid.addView(rowView)
        }
    }

    private fun createTile(contact: Contact, parent: LinearLayout): ItemContactBinding {
        val tile = ItemContactBinding.inflate(layoutInflater, parent, false)
        tile.name.text = contact.name
        // TalkBack deve dire cosa succede davvero: su un Fire senza telefono il tocco
        // mostra il numero, non apre Skype.
        val plan = SosDialPlan.forContactTap(contact, currentCapabilities())
        tile.root.contentDescription = getString(
            if (plan is SosDialPlan.Dial || plan is SosDialPlan.WifiCall) {
                R.string.contact_call_description
            } else {
                R.string.contact_number_description
            },
            contact.name,
        )
        tile.root.setOnClickListener { dial(contact) }

        showInitial(tile, contact)
        contact.photoPath?.let { photoPath ->
            lifecycleScope.launch {
                val targetPx = (PHOTO_TARGET_DP * resources.displayMetrics.density).toInt()
                val bitmap = photoCache.get(photoPath, targetPx)
                if (bitmap != null) {
                    tile.photo.setImageBitmap(bitmap)
                    tile.photo.isVisible = true
                    tile.initial.isVisible = false
                }
            }
        }
        return tile
    }

    private fun showInitial(tile: ItemContactBinding, contact: Contact) {
        tile.initial.text = contact.initial
        tile.initial.isVisible = true
        tile.photo.isVisible = false
    }

    /**
     * Tocco normale su un contatto: il dialer si apre solo se il dispositivo ha un modulo
     * telefonico. Su un Fire 7 senza SIM `tel:` viene catturato da Skype, che è dismesso e
     * si ferma sul login Microsoft: meglio mostrare il numero in grande.
     */
    private fun dial(contact: Contact) {
        val plan = SosDialPlan.forContactTap(contact, currentCapabilities())
        if (plan == null) showMessage(R.string.contact_call_failed) else launchPlan(plan)
    }

    // --- SOS -----------------------------------------------------------------

    private fun createSosTile(parent: LinearLayout): ItemSosBinding {
        val tile = ItemSosBinding.inflate(layoutInflater, parent, false)
        tile.root.contentDescription = getString(
            if (sosRequiresHold) R.string.sos_description_hold else R.string.sos_description_tap,
        )

        if (sosRequiresHold) {
            setSosTouchListener(tile.root)
        }
        // TalkBack e tastiera mandano un click, non un touch: il countdown parte subito.
        tile.root.setOnClickListener { startSos() }
        return tile
    }

    /**
     * Pressione prolungata: il click non arriva perché il listener consuma il gesto.
     * Il `performClick` non va chiamato sul rilascio, altrimenti un tap breve
     * riavvierebbe la sequenza appena annullata.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun setSosTouchListener(view: View) {
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startSos()
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (sosSequence.release(SystemClock.elapsedRealtime()) is SosState.Idle) {
                        stopSosTicker()
                        hideSosOverlay()
                    }
                    true
                }

                else -> false
            }
        }
    }

    private fun startSos() {
        if (sosSequence.state !is SosState.Idle) return

        val contact = EmergencyContacts.resolve(
            Graph.contactRepository.contacts.value,
            preferences.emergencyContactIds,
        )
        if (contact == null) {
            showMessage(R.string.sos_no_contact)
            return
        }

        sosContact = contact
        lastSosSecond = -1
        val now = SystemClock.elapsedRealtime()
        sosSequence.press(now)
        renderSos(now)
        startSosTicker()
    }

    private fun startSosTicker() {
        sosTicker?.cancel()
        sosTicker = lifecycleScope.launch {
            while (isActive) {
                val now = SystemClock.elapsedRealtime()
                val state = sosSequence.tick(now)
                renderSos(now)

                when (state) {
                    is SosState.Triggered -> {
                        triggerSos()
                        return@launch
                    }

                    is SosState.Idle -> return@launch

                    else -> delay(TICK_MILLIS)
                }
            }
        }
    }

    private fun renderSos(now: Long) {
        when (sosSequence.state) {
            is SosState.Holding -> {
                if (!binding.sosOverlay.isVisible) {
                    showSosOverlay()
                    binding.sosCountdown.text = getString(R.string.sos_tile_label)
                    val message = getString(
                        R.string.sos_hold_message,
                        sosContact?.name.orEmpty(),
                    )
                    binding.sosMessage.text = message
                    binding.sosMessage.announceForAccessibility(message)
                }
            }

            is SosState.Counting -> {
                if (!binding.sosOverlay.isVisible) showSosOverlay()
                val seconds = sosSequence.remainingSeconds(now)
                if (seconds != lastSosSecond) {
                    lastSosSecond = seconds
                    binding.sosCountdown.text = seconds.toString()

                    val name = sosContact?.name.orEmpty()
                    val message = when (seconds) {
                        3 -> getString(R.string.sos_countdown_start, name)
                        1 -> getString(R.string.sos_countdown_one, name)
                        else -> getString(R.string.sos_countdown_message, name, seconds)
                    }
                    binding.sosMessage.text = message
                    // Il testo visivo resta corto per il font al 200%; l'istruzione su
                    // ANNULLA serve solo a chi ascolta, che non vede il pulsante.
                    val announcement = if (seconds == 3) {
                        getString(R.string.sos_countdown_start_announcement, name)
                    } else {
                        message
                    }
                    binding.sosMessage.announceForAccessibility(announcement)
                }
            }

            else -> Unit
        }
    }

    private fun triggerSos() {
        val contact = sosContact
        val plan = SosDialPlan.forContact(contact, currentCapabilities())

        // Il ticker è la coroutine che ci ha chiamato: si ferma da sola con return@launch.
        sosTicker = null
        sosSequence.reset()
        hideSosOverlay()

        if (plan == null) {
            showMessage(R.string.sos_no_contact)
            return
        }
        launchPlan(plan)
    }

    private fun cancelSos() {
        stopSosTicker()
        sosSequence.cancel()
        hideSosOverlay()
        Toast.makeText(this, R.string.sos_cancelled, Toast.LENGTH_SHORT).show()
    }

    private fun stopSosTicker() {
        sosTicker?.cancel()
        sosTicker = null
    }

    /**
     * L'overlay copre la griglia: da quel momento i contatti non devono più essere
     * raggiungibili da TalkBack, altrimenti una passata di dito potrebbe attivarne uno
     * che l'anziano non vede più.
     */
    private fun showSosOverlay() {
        binding.sosOverlay.isVisible = true
        setHomeAccessible(false)
    }

    private fun hideSosOverlay() {
        binding.sosOverlay.isVisible = false
        setHomeAccessible(true)
        lastSosSecond = -1
        sosContact = null
    }

    private fun showNumberOverlay(plan: SosDialPlan.ShowNumber) {
        binding.sosNumberTitle.text = getString(R.string.sos_number_title, plan.contactName)
        binding.sosNumberValue.text = plan.phoneNumber
        binding.sosNumberOverlay.isVisible = true
        setHomeAccessible(false)
        playAttentionTone()
    }

    private fun hideNumberOverlay() {
        binding.sosNumberOverlay.isVisible = false
        setHomeAccessible(true)
    }

    private fun setHomeAccessible(accessible: Boolean) {
        val mode = if (accessible) {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        binding.contactGrid.importantForAccessibility = mode
        binding.emptyState.importantForAccessibility = mode
    }

    /**
     * Beep breve quando compare il numero: l'anziano può non accorgersi del cambio di
     * schermata, ma sente che è successo qualcosa. È un rinforzo, non l'unico feedback:
     * nome e numero restano in grande. Se l'audio non è disponibile si prosegue.
     */
    private fun playAttentionTone() {
        var generator = toneGenerator
        if (generator == null) {
            generator = try {
                ToneGenerator(AudioManager.STREAM_MUSIC, TONE_VOLUME)
            } catch (e: RuntimeException) {
                null
            }
            toneGenerator = generator
        }
        try {
            generator?.startTone(ToneGenerator.TONE_PROP_BEEP2, TONE_MILLIS)
        } catch (e: RuntimeException) {
            // Audio non disponibile: resta il feedback visivo.
        }
    }

    @Suppress("DEPRECATION")
    private fun currentCapabilities(): DeviceCapabilities {
        val hasTelephony = packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        val hasSim = if (hasTelephony) {
            val telephony = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            telephony?.simState == TelephonyManager.SIM_STATE_READY
        } else {
            false
        }
        val canPlaceCalls = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CALL_PHONE,
        ) == PackageManager.PERMISSION_GRANTED

        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", "0", null))
        val hasDialer = packageManager.resolveActivity(
            dialIntent,
            PackageManager.MATCH_DEFAULT_ONLY,
        ) != null
        val connectivity = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val hasNetwork = connectivity?.activeNetworkInfo?.isConnected == true
        val hasWifiCallApp = try {
            val client = packageManager.getPackageInfo(LINPHONE_PACKAGE, 0)
            client.versionCode == LINPHONE_VERSION_CODE && packageManager.resolveActivity(
                wifiCallIntent("sip:test@example.org"),
                PackageManager.MATCH_DEFAULT_ONLY,
            ) != null
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }

        return DeviceCapabilities(
            hasTelephony = hasTelephony,
            hasSim = hasSim,
            canPlaceCalls = canPlaceCalls,
            hasDialer = hasDialer,
            hasNetwork = hasNetwork,
            hasWifiCallApp = hasWifiCallApp,
        )
    }

    /**
     * Prima di ogni chiamata i flussi audio vanno al massimo: l'altoparlante del Fire 7
     * è debole e il client SIP non alza il volume da solo. Se il sistema rifiuta la
     * modifica la chiamata parte lo stesso: il guadagno di Linphone resta la regolazione
     * principale.
     */
    private fun launchPlan(plan: SosDialPlan) {
        when (plan) {
            is SosDialPlan.Call -> {
                CallAudio.raiseForCall(this)
                startPhoneIntent(Intent.ACTION_CALL, plan)
            }

            is SosDialPlan.Dial -> {
                CallAudio.raiseForCall(this)
                startPhoneIntent(Intent.ACTION_DIAL, plan)
            }

            is SosDialPlan.WifiCall -> startWifiCall(plan)

            is SosDialPlan.ShowNumber -> showNumber(plan)
        }
    }

    private fun wifiCallIntent(uri: String): Intent =
        Intent(LINPHONE_CALL_ACTION).setPackage(LINPHONE_PACKAGE).putExtra("NumberToCall", uri)

    private fun startWifiCall(plan: SosDialPlan.WifiCall) {
        val fallback = SosDialPlan.ShowNumber(plan.contactName, plan.phoneNumber)
        val capabilities = currentCapabilities()
        if (!capabilities.hasNetwork || !capabilities.hasWifiCallApp) {
            showNumber(fallback)
            return
        }
        CallAudio.raiseForCall(this)
        try {
            startActivity(wifiCallIntent(plan.uri))
        } catch (e: ActivityNotFoundException) {
            showNumber(fallback)
        } catch (e: SecurityException) {
            showNumber(fallback)
        }
    }

    private fun startPhoneIntent(action: String, plan: SosDialPlan) {
        val uri = Uri.fromParts("tel", plan.phoneNumber, null)
        try {
            startActivity(Intent(action, uri))
        } catch (e: ActivityNotFoundException) {
            showNumber(SosDialPlan.ShowNumber(plan.contactName, plan.phoneNumber))
        } catch (e: SecurityException) {
            // Permesso revocato tra il controllo e la chiamata: mostriamo il numero.
            showNumber(SosDialPlan.ShowNumber(plan.contactName, plan.phoneNumber))
        }
    }

    private fun showNumber(plan: SosDialPlan.ShowNumber) {
        showNumberOverlay(plan)
        binding.sosNumberValue.announceForAccessibility(
            getString(R.string.sos_number_announcement, plan.contactName, plan.phoneNumber),
        )
    }

    // --- Ciclo di vita e kiosk ----------------------------------------------

    /**
     * Indietro non chiude mai la home: l'unica uscita è la sequenza del caregiver.
     * Durante SOS e schermata del numero lo stesso gesto serve ad annullare o chiudere,
     * perché l'anziano non deve restare bloccato dietro un overlay.
     */
    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    when {
                        binding.sosNumberOverlay.isVisible -> hideNumberOverlay()
                        binding.sosOverlay.isVisible -> cancelSos()
                        else -> Unit
                    }
                }
            },
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!::binding.isInitialized) return

        // Aprire 2ndCare è un rientro esplicito: la pausa del caregiver finisce qui.
        clearKioskPause()

        // HOME premuto mentre la home è già davanti: se è rimasta aperta la schermata
        // del numero, torna alla griglia. Il countdown SOS non si annulla da qui:
        // l'emergenza resta sotto il controllo esplicito di ANNULLA.
        if (binding.sosNumberOverlay.isVisible) hideNumberOverlay()
        if (isDefaultHome()) SystemPanels.collapse(this)
    }

    /**
     * Non azzeriamo la pausa in `onResume`: durante l'uscita verso il launcher la home
     * può tornare visibile per un istante e cancellerebbe la pausa prima che il launcher
     * sia davanti. La azzeriamo solo quando 2ndCare viene aperta davvero.
     */
    private fun clearKioskPause() {
        if (Graph.preferences.kioskPausedUntil != 0L) {
            Graph.preferences.kioskPausedUntil = 0L
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) {
            lostWindowFocus = true
            return
        }
        if (!lostWindowFocus) return
        lostWindowFocus = false

        // Su API 21-22 una tendina può restare sopra la home. Al ritorno del focus
        // la chiudiamo, ma solo se siamo davvero il launcher: durante la scelta del
        // launcher il dialogo di sistema deve poter restare visibile.
        if (isDefaultHome()) SystemPanels.collapse(this)
    }

    private fun isDefaultHome(): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == packageName
    }

    override fun onDestroy() {
        stopSosTicker()
        toneGenerator?.release()
        toneGenerator = null
        super.onDestroy()
    }

    private fun showMessage(resId: Int) {
        Toast.makeText(this, resId, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val COLUMNS = 2
        const val PHOTO_TARGET_DP = 120
        const val TICK_MILLIS = 100L
        const val TONE_VOLUME = 80
        const val TONE_MILLIS = 250
        const val LINPHONE_PACKAGE = "org.linphone"
        const val LINPHONE_CALL_ACTION = "org.linphone.intent.action.CallLaunched"
        const val LINPHONE_VERSION_CODE = 4310
    }
}
