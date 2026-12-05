package org.secondcare.launcher.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.CheckBox
import android.widget.DatePicker
import android.widget.TimePicker
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.secondcare.launcher.R
import org.secondcare.launcher.core.Graph
import org.secondcare.launcher.core.Limits
import org.secondcare.launcher.core.ReminderOrdering
import org.secondcare.launcher.core.ReminderTimeCalculator
import org.secondcare.launcher.core.Result
import org.secondcare.launcher.core.WifiCallAddress
import org.secondcare.launcher.data.PinHasher
import org.secondcare.launcher.data.PhotoSampling
import org.secondcare.launcher.databinding.ActivityCaregiverBinding
import org.secondcare.launcher.databinding.DialogWifiCallBinding
import org.secondcare.launcher.databinding.ItemCaregiverAppointmentBinding
import org.secondcare.launcher.databinding.ItemCaregiverContactBinding
import org.secondcare.launcher.databinding.ItemCaregiverMedicationBinding
import org.secondcare.launcher.domain.AppointmentReminder
import org.secondcare.launcher.domain.Contact
import org.secondcare.launcher.domain.MedicationReminder
import org.secondcare.launcher.domain.ReminderAlarmRequest
import org.secondcare.launcher.kiosk.HomeGuardService
import org.secondcare.launcher.service.ReminderAlarmIntents
import java.io.IOException
import java.util.Calendar

/**
 * Schermata del familiare: aggiunge e rimuove contatti, protetta da PIN.
 *
 * È una Activity separata, non una vista della home: l'anziano non deve poterci finire
 * con il tasto Indietro, e la home deve restare un unico livello di navigazione
 * (AGENTS.md §8). L'unico ingresso è la sequenza di 5 tap in `HomeActivity`.
 *
 * Il PIN viene verificato su [Dispatchers.Default]: PBKDF2 è volutamente lento e sul main
 * thread bloccherebbe l'interfaccia.
 */
class CaregiverActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCaregiverBinding
    private val photoCache by lazy { PhotoCache(Graph.contactPhotoStore) }
    private val repository get() = Graph.contactRepository
    private val preferences by lazy { Graph.preferences }
    private val medicationRepository get() = Graph.medicationRepository
    private val appointmentRepository get() = Graph.appointmentRepository

    private var creatingPin = false
    private var failedAttempts = 0
    private var pendingPhotoUri: Uri? = null

    private var editingMedication: MedicationReminder? = null
    private var editingAppointment: AppointmentReminder? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityCaregiverBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.backButton.setOnClickListener { finish() }
        binding.exitKiosk.setOnClickListener { confirmExitKiosk() }
        binding.homeGuardSettings.setOnClickListener { openAccessibilitySettings() }
        binding.pinSubmit.setOnClickListener { onPinSubmit() }
        binding.choosePhoto.setOnClickListener { choosePhoto() }
        binding.saveContact.setOnClickListener { saveContact() }
        binding.callPermissionButton.setOnClickListener { requestCallPermission() }
        updateCallPermission()
        updateHomeGuardStatus()
        setupHearingBoost()
        setupReminders()

        if (preferences.pinCredential == null) {
            showPinCreation()
        } else {
            showPinEntry()
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                repository.contacts.collect { contacts -> renderContacts(contacts) }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                medicationRepository.reminders.collect { reminders -> renderMedications(reminders) }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                appointmentRepository.appointments.collect { reminders -> renderAppointments(reminders) }
            }
        }
    }

    // --- PIN -----------------------------------------------------------------

    private fun showPinCreation() {
        creatingPin = true
        binding.pinTitle.setText(R.string.caregiver_create_pin)
        binding.pinConfirmInput.isVisible = true
        binding.pinConfirmInput.text?.clear()
        binding.pinInput.text?.clear()
        binding.pinError.isVisible = false
        binding.pinContainer.isVisible = true
        binding.manageContainer.isVisible = false
    }

    private fun showPinEntry() {
        creatingPin = false
        binding.pinTitle.setText(R.string.caregiver_enter_pin)
        binding.pinConfirmInput.isVisible = false
        binding.pinInput.text?.clear()
        binding.pinError.isVisible = false
        binding.pinContainer.isVisible = true
        binding.manageContainer.isVisible = false
    }

    private fun onPinSubmit() {
        val now = System.currentTimeMillis()
        if (now < preferences.pinLockedUntil) {
            showPinError(R.string.caregiver_pin_locked)
            return
        }

        val pin = binding.pinInput.text?.toString().orEmpty()
        if (pin.length !in PinHasher.MIN_LENGTH..PinHasher.MAX_LENGTH) {
            showPinError(R.string.caregiver_pin_invalid)
            return
        }

        if (creatingPin) {
            val confirmation = binding.pinConfirmInput.text?.toString().orEmpty()
            if (pin != confirmation) {
                showPinError(R.string.caregiver_pin_mismatch)
                return
            }
            setPinBusy(true)
            lifecycleScope.launch {
                val credential = withContext(Dispatchers.Default) {
                    PinHasher.create(pin.toCharArray())
                }
                preferences.pinCredential = credential
                setPinBusy(false)
                enterManagement()
            }
        } else {
            verifyPin(pin)
        }
    }

    private fun verifyPin(pin: String) {
        val credential = preferences.pinCredential
        if (credential == null) {
            showPinCreation()
            return
        }

        setPinBusy(true)
        lifecycleScope.launch {
            val valid = withContext(Dispatchers.Default) {
                PinHasher.verify(pin.toCharArray(), credential)
            }
            setPinBusy(false)

            if (valid) {
                failedAttempts = 0
                enterManagement()
            } else {
                onWrongPin()
            }
        }
    }

    private fun onWrongPin() {
        failedAttempts++
        binding.pinInput.text?.clear()

        if (failedAttempts >= MAX_ATTEMPTS) {
            failedAttempts = 0
            preferences.pinLockedUntil = System.currentTimeMillis() + LOCK_MILLIS
            showPinError(R.string.caregiver_pin_locked)
        } else {
            showPinError(R.string.caregiver_pin_wrong)
        }
    }

    private fun enterManagement() {
        binding.pinInput.text?.clear()
        binding.pinConfirmInput.text?.clear()
        binding.pinContainer.isVisible = false
        binding.manageContainer.isVisible = true
        lifecycleScope.launch { repository.refresh() }
        lifecycleScope.launch { medicationRepository.refresh() }
        lifecycleScope.launch { appointmentRepository.refresh() }
    }

    private fun setPinBusy(busy: Boolean) {
        binding.pinSubmit.isEnabled = !busy
        binding.pinSubmit.setText(if (busy) R.string.caregiver_verifying else R.string.caregiver_confirm)
    }

    private fun showPinError(resId: Int) {
        binding.pinError.setText(resId)
        binding.pinError.isVisible = true
    }

    // --- Rubrica -------------------------------------------------------------

    private fun renderContacts(contacts: List<Contact>) {
        binding.contactList.removeAllViews()
        val emergencyIds = preferences.emergencyContactIds

        contacts.forEach { contact ->
            val row = ItemCaregiverContactBinding.inflate(layoutInflater, binding.contactList, false)
            row.name.text = contact.name
            row.phone.text = contact.phoneNumber
            row.remove.contentDescription = getString(R.string.caregiver_remove_description, contact.name)
            row.remove.setOnClickListener { confirmRemove(contact) }
            row.editWifi.contentDescription = getString(R.string.caregiver_wifi_edit_description, contact.name)
            row.editWifi.setOnClickListener { editWifiCallUri(contact) }
            row.initial.text = contact.initial

            val position = emergencyIds.indexOf(contact.id)
            if (position >= 0) {
                row.emergency.text = getString(R.string.caregiver_emergency_selected, position + 1)
                row.emergency.contentDescription = getString(
                    R.string.caregiver_emergency_description_remove,
                    contact.name,
                )
            } else {
                row.emergency.setText(R.string.caregiver_emergency_add)
                row.emergency.contentDescription = getString(
                    R.string.caregiver_emergency_description_add,
                    contact.name,
                )
            }
            row.emergency.setOnClickListener { toggleEmergency(contact) }

            contact.photoPath?.let { photoPath ->
                lifecycleScope.launch {
                    val targetPx = (PHOTO_PREVIEW_DP * resources.displayMetrics.density).toInt()
                    val bitmap = photoCache.get(photoPath, targetPx)
                    if (bitmap != null) {
                        row.photo.setImageBitmap(bitmap)
                        row.photo.isVisible = true
                        row.initial.isVisible = false
                    }
                }
            }
            binding.contactList.addView(row.root)
        }

        val full = contacts.size >= Limits.MAX_CONTACTS
        binding.addForm.isVisible = !full
        binding.limitMessage.isVisible = full
    }

    /**
     * L'ordine dei tap è l'ordine di chiamata: il primo scelto è il contatto preferito.
     * Il numero sul pulsante rende visibile la posizione senza aggiungere icone.
     */
    private fun toggleEmergency(contact: Contact) {
        val current = preferences.emergencyContactIds
        preferences.emergencyContactIds = if (contact.id in current) {
            current - contact.id
        } else {
            current + contact.id
        }
        renderContacts(repository.contacts.value)
    }

    private fun confirmRemove(contact: Contact) {
        AlertDialog.Builder(this)
            .setTitle(R.string.caregiver_remove_title)
            .setMessage(getString(R.string.caregiver_remove_question, contact.name))
            .setNegativeButton(R.string.caregiver_cancel, null)
            .setPositiveButton(R.string.caregiver_remove) { _, _ -> removeContact(contact) }
            .show()
    }

    private fun removeContact(contact: Contact) {
        lifecycleScope.launch {
            val result = repository.remove(contact.id)
            if (result is Result.Failure) {
                showManageError(R.string.caregiver_save_failed)
                return@launch
            }
            contact.photoPath?.let(Graph.contactPhotoStore::delete)
            // Un id rimasto nelle preferenze non è pericoloso (viene ignorato), ma
            // mostrerebbe "Emergenza 2" senza un "Emergenza 1": meglio ripulirlo.
            preferences.emergencyContactIds = preferences.emergencyContactIds - contact.id
            renderContacts(repository.contacts.value)
            Toast.makeText(this@CaregiverActivity, R.string.caregiver_removed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveContact() {
        val name = binding.nameInput.text?.toString().orEmpty().trim()
        val phone = binding.phoneInput.text?.toString().orEmpty().trim()
        val wifiUri = binding.wifiCallInput.text?.toString().orEmpty().trim()
        if (name.isEmpty() || phone.isEmpty()) {
            showManageError(R.string.caregiver_required_fields)
            return
        }
        if (wifiUri.isNotEmpty() && !WifiCallAddress.isValid(wifiUri)) {
            showManageError(R.string.caregiver_wifi_invalid)
            return
        }
        if (repository.contacts.value.size >= Limits.MAX_CONTACTS) {
            showManageError(R.string.caregiver_max_contacts, Limits.MAX_CONTACTS)
            return
        }

        setSaveBusy(true)
        lifecycleScope.launch {
            val photoName = pendingPhotoUri?.let { uri -> storePhoto(uri) }

            val added = repository.add(name = name, phoneNumber = phone, photoPath = photoName, wifiCallUri = wifiUri)
            if (added is Result.Failure) {
                // Nessun file orfano se il contatto non è stato salvato.
                photoName?.let(Graph.contactPhotoStore::delete)
                showManageError(R.string.caregiver_save_failed)
            } else {
                resetForm()
                Toast.makeText(this@CaregiverActivity, R.string.caregiver_saved, Toast.LENGTH_SHORT).show()
            }
            setSaveBusy(false)
        }
    }

    private fun editWifiCallUri(contact: Contact) {
        val form = DialogWifiCallBinding.inflate(layoutInflater)
        form.wifiCallInput.setText(contact.wifiCallUri.orEmpty())
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.caregiver_wifi_edit_title, contact.name))
            .setView(form.root)
            .setNegativeButton(R.string.caregiver_cancel, null)
            .setPositiveButton(R.string.caregiver_wifi_save, null)
            .create()
        dialog.setOnShowListener {
            val save = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            save.setOnClickListener {
                val uri = form.wifiCallInput.text?.toString().orEmpty().trim()
                if (uri.isNotEmpty() && !WifiCallAddress.isValid(uri)) {
                    form.wifiCallError.setText(R.string.caregiver_wifi_invalid)
                    form.wifiCallError.isVisible = true
                } else {
                    save.isEnabled = false
                    lifecycleScope.launch {
                        when (repository.updateWifiCallUri(contact.id, uri)) {
                            is Result.Success -> dialog.dismiss()
                            is Result.Failure -> {
                                form.wifiCallError.setText(R.string.caregiver_save_failed)
                                form.wifiCallError.isVisible = true
                                save.isEnabled = true
                            }
                        }
                    }
                }
            }
        }
        dialog.show()
    }

    private suspend fun storePhoto(uri: Uri): String? {
        val bytes = withContext(Dispatchers.IO) { readBytes(uri) } ?: return null
        val stored = Graph.contactPhotoStore.save(bytes)
        return stored.valueOrNull()
    }

    private fun readBytes(uri: Uri): ByteArray? = try {
        contentResolver.openInputStream(uri)?.use { it.readBytes() }
    } catch (e: IOException) {
        // Il file scelto non è più leggibile: si salva il contatto senza foto.
        null
    } catch (e: SecurityException) {
        null
    }

    private fun resetForm() {
        pendingPhotoUri = null
        binding.nameInput.text?.clear()
        binding.phoneInput.text?.clear()
        binding.wifiCallInput.text?.clear()
        binding.photoPreview.isVisible = false
        binding.photoPreview.setImageBitmap(null)
        binding.choosePhoto.setText(R.string.caregiver_choose_photo)
        binding.formError.isVisible = false
    }

    private fun setSaveBusy(busy: Boolean) {
        binding.saveContact.isEnabled = !busy
        binding.choosePhoto.isEnabled = !busy
    }

    private fun showManageError(resId: Int, vararg args: Any) {
        binding.formError.text = getString(resId, *args)
        binding.formError.isVisible = true
    }

    override fun onResume() {
        super.onResume()
        // Permesso e Home Guard possono essere cambiati dalle Impostazioni.
        if (::binding.isInitialized) {
            updateCallPermission()
            updateHomeGuardStatus()
        }
    }

    // --- Permesso chiamata diretta -------------------------------------------

    /**
     * `CALL_PHONE` è pericoloso da API 23 in su. Va chiesto qui, dal caregiver, e mai
     * durante l'SOS: una finestra di sistema in mezzo a un'emergenza è un ostacolo.
     */
    private fun updateCallPermission() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CALL_PHONE,
        ) == PackageManager.PERMISSION_GRANTED
        binding.callPermissionBox.isVisible = !granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
    }

    private fun requestCallPermission() {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.CALL_PHONE),
            REQUEST_CALL_PERMISSION,
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_CALL_PERMISSION) return

        updateCallPermission()
        if (grantResults.firstOrNull() != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(
                this,
                R.string.caregiver_call_permission_denied,
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    // --- Rinforzo suoneria ----------------------------------------------------

    /**
     * Il flag è offline-first e si salva subito: il caregiver non deve premere "Salva"
     * e il servizio legge lo stesso valore da [Graph.preferences] al prossimo evento.
     */
    private fun setupHearingBoost() {
        binding.hearingBoostSwitch.isChecked = preferences.hearingBoostEnabled
        binding.hearingBoostSwitch.setOnCheckedChangeListener { _, checked ->
            preferences.hearingBoostEnabled = checked
            Toast.makeText(
                this,
                if (checked) R.string.caregiver_hearing_boost_on else R.string.caregiver_hearing_boost_off,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    // --- Promemoria medicine -------------------------------------------------

    private fun setupReminders() {
        setupMedicationForm()
        setupAppointmentForm()
        resetMedicationForm()
        resetAppointmentForm()
    }

    private fun setupMedicationForm() {
        dayCheckBoxes().forEachIndexed { index, checkBox ->
            checkBox.text = ReminderTexts.dayLabel(this, index + 1)
        }
        binding.medicationSave.setOnClickListener { saveMedication() }
        binding.medicationCancelEdit.setOnClickListener { resetMedicationForm() }
    }

    private fun dayCheckBoxes(): List<CheckBox> = listOf(
        binding.medicationDay1,
        binding.medicationDay2,
        binding.medicationDay3,
        binding.medicationDay4,
        binding.medicationDay5,
        binding.medicationDay6,
        binding.medicationDay7,
    )

    private fun selectedMedicationDays(): Set<Int> =
        dayCheckBoxes().mapIndexedNotNull { index, checkBox ->
            if (checkBox.isChecked) index + 1 else null
        }.toSet()

    private fun renderMedications(reminders: List<MedicationReminder>) {
        val ordered = ReminderOrdering.medications(reminders)
        binding.medicationList.removeAllViews()
        binding.medicationEmpty.isVisible = ordered.isEmpty()

        ordered.forEach { reminder ->
            val row = ItemCaregiverMedicationBinding.inflate(
                layoutInflater,
                binding.medicationList,
                false,
            )
            row.title.text = reminder.title
            row.schedule.text = getString(
                R.string.reminder_days_at_time,
                ReminderTexts.daysSummary(this, reminder.daysOfWeek),
                ReminderTexts.time(reminder.hour, reminder.minute),
            )
            row.enabled.setOnCheckedChangeListener(null)
            row.enabled.isChecked = reminder.enabled
            row.enabled.setOnCheckedChangeListener { _, checked ->
                setMedicationEnabled(reminder, checked)
            }
            row.edit.setOnClickListener { editMedication(reminder) }
            row.test.setOnClickListener {
                launchTestAlarm(ReminderAlarmRequest.medication(reminder, isTest = true))
            }
            row.delete.setOnClickListener { confirmDeleteMedication(reminder) }
            binding.medicationList.addView(row.root)
        }
    }

    private fun editMedication(reminder: MedicationReminder) {
        editingMedication = reminder
        binding.medicationTitleInput.setText(reminder.title)
        setTimePickerTime(binding.medicationTimePicker, reminder.hour, reminder.minute)
        dayCheckBoxes().forEachIndexed { index, checkBox ->
            checkBox.isChecked = (index + 1) in reminder.daysOfWeek
        }
        binding.medicationHighVolume.isChecked = reminder.highVolumeAlarm
        binding.medicationSave.setText(R.string.caregiver_medication_update)
        binding.medicationCancelEdit.isVisible = true
        binding.medicationFormError.isVisible = false
    }

    private fun resetMedicationForm() {
        editingMedication = null
        binding.medicationTitleInput.text?.clear()
        val calendar = Calendar.getInstance()
        setTimePickerTime(
            binding.medicationTimePicker,
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE),
        )
        dayCheckBoxes().forEach { it.isChecked = false }
        binding.medicationHighVolume.isChecked = false
        binding.medicationSave.setText(R.string.caregiver_medication_add)
        binding.medicationCancelEdit.isVisible = false
        binding.medicationFormError.isVisible = false
    }

    private fun saveMedication() {
        val title = binding.medicationTitleInput.text?.toString().orEmpty().trim()
        if (title.isEmpty()) {
            showMedicationError(R.string.caregiver_medication_required_title)
            return
        }
        val days = selectedMedicationDays()
        if (days.isEmpty()) {
            showMedicationError(R.string.caregiver_medication_required_days)
            return
        }
        val hour = timePickerHour(binding.medicationTimePicker)
        val minute = timePickerMinute(binding.medicationTimePicker)
        val highVolume = binding.medicationHighVolume.isChecked

        setMedicationBusy(true)
        lifecycleScope.launch {
            val editing = editingMedication
            if (editing == null) {
                val result = medicationRepository.add(title, hour, minute, days, highVolume)
                if (result is Result.Success) {
                    Graph.reminderScheduler.scheduleMedication(result.value)
                    resetMedicationForm()
                    Toast.makeText(
                        this@CaregiverActivity,
                        R.string.caregiver_medication_saved,
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    showMedicationError(R.string.caregiver_save_failed)
                }
            } else {
                val updated = editing.copy(
                    title = title,
                    hour = hour,
                    minute = minute,
                    daysOfWeek = days,
                    highVolumeAlarm = highVolume,
                )
                val result = medicationRepository.update(updated)
                if (result is Result.Success) {
                    if (updated.enabled) {
                        Graph.reminderScheduler.scheduleMedication(updated)
                    } else {
                        Graph.reminderScheduler.cancelMedication(updated.id)
                    }
                    resetMedicationForm()
                    Toast.makeText(
                        this@CaregiverActivity,
                        R.string.caregiver_medication_updated,
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    showMedicationError(R.string.caregiver_save_failed)
                }
            }
            setMedicationBusy(false)
        }
    }

    private fun setMedicationEnabled(reminder: MedicationReminder, enabled: Boolean) {
        lifecycleScope.launch {
            when (medicationRepository.setEnabled(reminder.id, enabled)) {
                is Result.Success -> {
                    if (enabled) {
                        Graph.reminderScheduler.scheduleMedication(reminder.copy(enabled = true))
                    } else {
                        Graph.reminderScheduler.cancelMedication(reminder.id)
                    }
                }
                is Result.Failure -> {
                    showMedicationError(R.string.caregiver_save_failed)
                    renderMedications(medicationRepository.reminders.value)
                }
            }
        }
    }

    private fun confirmDeleteMedication(reminder: MedicationReminder) {
        AlertDialog.Builder(this)
            .setTitle(R.string.reminder_delete_title)
            .setMessage(getString(R.string.reminder_delete_question, reminder.title))
            .setNegativeButton(R.string.caregiver_cancel, null)
            .setPositiveButton(R.string.reminder_delete) { _, _ -> deleteMedication(reminder) }
            .show()
    }

    private fun deleteMedication(reminder: MedicationReminder) {
        lifecycleScope.launch {
            when (medicationRepository.remove(reminder.id)) {
                is Result.Success -> {
                    Graph.reminderScheduler.cancelMedication(reminder.id)
                    if (editingMedication?.id == reminder.id) resetMedicationForm()
                    Toast.makeText(
                        this@CaregiverActivity,
                        R.string.caregiver_medication_deleted,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                is Result.Failure -> showMedicationError(R.string.caregiver_save_failed)
            }
        }
    }

    private fun showMedicationError(resId: Int) {
        binding.medicationFormError.setText(resId)
        binding.medicationFormError.isVisible = true
    }

    private fun setMedicationBusy(busy: Boolean) {
        binding.medicationSave.isEnabled = !busy
    }

    // --- Appuntamenti e visite -----------------------------------------------

    private fun setupAppointmentForm() {
        binding.appointmentSave.setOnClickListener { saveAppointment() }
        binding.appointmentCancelEdit.setOnClickListener { resetAppointmentForm() }
    }

    private fun renderAppointments(reminders: List<AppointmentReminder>) {
        val ordered = ReminderOrdering.appointments(reminders)
        binding.appointmentList.removeAllViews()
        binding.appointmentEmpty.isVisible = ordered.isEmpty()

        ordered.forEach { reminder ->
            val row = ItemCaregiverAppointmentBinding.inflate(
                layoutInflater,
                binding.appointmentList,
                false,
            )
            row.title.text = reminder.title
            row.schedule.text = getString(
                R.string.caregiver_appointment_detail,
                ReminderTexts.date(this, reminder.year, reminder.month, reminder.dayOfMonth),
                ReminderTexts.time(reminder.hour, reminder.minute),
            )
            row.advance.text = ReminderTexts.advanceLabel(this, reminder.advanceMinutes)
            row.completed.isVisible = reminder.completed
            row.enabled.setOnCheckedChangeListener(null)
            row.enabled.isChecked = reminder.enabled
            row.enabled.isEnabled = !reminder.completed
            row.enabled.setOnCheckedChangeListener { _, checked ->
                setAppointmentEnabled(reminder, checked)
            }
            row.edit.setOnClickListener { editAppointment(reminder) }
            row.test.setOnClickListener {
                launchTestAlarm(ReminderAlarmRequest.appointment(reminder, isTest = true))
            }
            row.delete.setOnClickListener { confirmDeleteAppointment(reminder) }
            binding.appointmentList.addView(row.root)
        }
    }

    private fun editAppointment(reminder: AppointmentReminder) {
        editingAppointment = reminder
        binding.appointmentTitleInput.setText(reminder.title)
        setAppointmentDate(
            binding.appointmentDatePicker,
            reminder.year,
            reminder.month,
            reminder.dayOfMonth,
        )
        setTimePickerTime(binding.appointmentTimePicker, reminder.hour, reminder.minute)
        when (reminder.advanceMinutes) {
            30 -> binding.appointmentAdvance30.isChecked = true
            60 -> binding.appointmentAdvance60.isChecked = true
            120 -> binding.appointmentAdvance120.isChecked = true
            else -> binding.appointmentAdvance0.isChecked = true
        }
        binding.appointmentHighVolume.isChecked = reminder.highVolumeAlarm
        binding.appointmentSave.setText(R.string.caregiver_appointment_update)
        binding.appointmentCancelEdit.isVisible = true
        binding.appointmentFormError.isVisible = false
    }

    private fun resetAppointmentForm() {
        editingAppointment = null
        binding.appointmentTitleInput.text?.clear()
        val calendar = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, DEFAULT_APPOINTMENT_HOUR)
            set(Calendar.MINUTE, 0)
        }
        setAppointmentDate(
            binding.appointmentDatePicker,
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH),
        )
        setTimePickerTime(
            binding.appointmentTimePicker,
            DEFAULT_APPOINTMENT_HOUR,
            0,
        )
        binding.appointmentAdvance0.isChecked = true
        binding.appointmentHighVolume.isChecked = false
        binding.appointmentSave.setText(R.string.caregiver_appointment_add)
        binding.appointmentCancelEdit.isVisible = false
        binding.appointmentFormError.isVisible = false
    }

    private fun saveAppointment() {
        val title = binding.appointmentTitleInput.text?.toString().orEmpty().trim()
        if (title.isEmpty()) {
            showAppointmentError(R.string.caregiver_appointment_required_title)
            return
        }

        val datePicker = binding.appointmentDatePicker
        val year = datePicker.year
        val month = datePicker.month + 1
        val dayOfMonth = datePicker.dayOfMonth
        val hour = timePickerHour(binding.appointmentTimePicker)
        val minute = timePickerMinute(binding.appointmentTimePicker)
        val advanceMinutes = selectedAdvanceMinutes()
        val highVolume = binding.appointmentHighVolume.isChecked
        val editing = editingAppointment

        // Un allarme già scaduto non suonerebbe mai: meglio dirlo subito.
        val candidate = AppointmentReminder(
            id = editing?.id ?: VALIDATION_ID,
            title = title,
            year = year,
            month = month,
            dayOfMonth = dayOfMonth,
            hour = hour,
            minute = minute,
            advanceMinutes = advanceMinutes,
            highVolumeAlarm = highVolume,
            completed = false,
        )
        if (ReminderTimeCalculator.appointmentTriggerAt(candidate, System.currentTimeMillis()) == null) {
            showAppointmentError(R.string.caregiver_appointment_past)
            return
        }

        setAppointmentBusy(true)
        lifecycleScope.launch {
            if (editing == null) {
                val result = appointmentRepository.add(
                    title = title,
                    year = year,
                    month = month,
                    dayOfMonth = dayOfMonth,
                    hour = hour,
                    minute = minute,
                    advanceMinutes = advanceMinutes,
                    highVolumeAlarm = highVolume,
                )
                if (result is Result.Success) {
                    Graph.reminderScheduler.scheduleAppointment(result.value)
                    resetAppointmentForm()
                    Toast.makeText(
                        this@CaregiverActivity,
                        R.string.caregiver_appointment_saved,
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    showAppointmentError(R.string.caregiver_save_failed)
                }
            } else {
                val updated = editing.copy(
                    title = title,
                    year = year,
                    month = month,
                    dayOfMonth = dayOfMonth,
                    hour = hour,
                    minute = minute,
                    advanceMinutes = advanceMinutes,
                    highVolumeAlarm = highVolume,
                    enabled = true,
                    completed = false,
                )
                val result = appointmentRepository.update(updated)
                if (result is Result.Success) {
                    Graph.reminderScheduler.scheduleAppointment(updated)
                    resetAppointmentForm()
                    Toast.makeText(
                        this@CaregiverActivity,
                        R.string.caregiver_appointment_updated,
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    showAppointmentError(R.string.caregiver_save_failed)
                }
            }
            setAppointmentBusy(false)
        }
    }

    private fun setAppointmentEnabled(reminder: AppointmentReminder, enabled: Boolean) {
        lifecycleScope.launch {
            when (appointmentRepository.setEnabled(reminder.id, enabled)) {
                is Result.Success -> {
                    if (enabled) {
                        Graph.reminderScheduler.scheduleAppointment(reminder.copy(enabled = true))
                    } else {
                        Graph.reminderScheduler.cancelAppointment(reminder.id)
                    }
                }
                is Result.Failure -> {
                    showAppointmentError(R.string.caregiver_save_failed)
                    renderAppointments(appointmentRepository.appointments.value)
                }
            }
        }
    }

    private fun confirmDeleteAppointment(reminder: AppointmentReminder) {
        AlertDialog.Builder(this)
            .setTitle(R.string.reminder_delete_title)
            .setMessage(getString(R.string.reminder_delete_question, reminder.title))
            .setNegativeButton(R.string.caregiver_cancel, null)
            .setPositiveButton(R.string.reminder_delete) { _, _ -> deleteAppointment(reminder) }
            .show()
    }

    private fun deleteAppointment(reminder: AppointmentReminder) {
        lifecycleScope.launch {
            when (appointmentRepository.remove(reminder.id)) {
                is Result.Success -> {
                    Graph.reminderScheduler.cancelAppointment(reminder.id)
                    if (editingAppointment?.id == reminder.id) resetAppointmentForm()
                    Toast.makeText(
                        this@CaregiverActivity,
                        R.string.caregiver_appointment_deleted,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                is Result.Failure -> showAppointmentError(R.string.caregiver_save_failed)
            }
        }
    }

    private fun selectedAdvanceMinutes(): Int = when (binding.appointmentAdvanceGroup.checkedRadioButtonId) {
        R.id.appointment_advance_30 -> 30
        R.id.appointment_advance_60 -> 60
        R.id.appointment_advance_120 -> 120
        else -> 0
    }

    private fun showAppointmentError(resId: Int) {
        binding.appointmentFormError.setText(resId)
        binding.appointmentFormError.isVisible = true
    }

    private fun setAppointmentBusy(busy: Boolean) {
        binding.appointmentSave.isEnabled = !busy
    }

    private fun launchTestAlarm(request: ReminderAlarmRequest) {
        val intent = Intent(this, ReminderAlarmActivity::class.java)
        ReminderAlarmIntents.write(intent, request)
        startActivity(intent)
    }

    private fun setAppointmentDate(picker: DatePicker, year: Int, month: Int, dayOfMonth: Int) {
        picker.updateDate(year, month - 1, dayOfMonth)
    }

    @Suppress("DEPRECATION")
    private fun timePickerHour(picker: TimePicker): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) picker.hour else picker.currentHour

    @Suppress("DEPRECATION")
    private fun timePickerMinute(picker: TimePicker): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) picker.minute else picker.currentMinute

    @Suppress("DEPRECATION")
    private fun setTimePickerTime(picker: TimePicker, hour: Int, minute: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            picker.hour = hour
            picker.minute = minute
        } else {
            picker.currentHour = hour
            picker.currentMinute = minute
        }
    }

    // --- Home Guard e uscita temporanea --------------------------------------

    private fun updateHomeGuardStatus() {
        val enabled = HomeGuardService.isEnabled(this)
        val paused = enabled && preferences.kioskPausedUntil > System.currentTimeMillis()
        binding.homeGuardStatus.setText(
            when {
                !enabled -> R.string.caregiver_home_guard_inactive
                paused -> R.string.caregiver_home_guard_paused
                else -> R.string.caregiver_home_guard_active
            },
        )
    }

    /**
     * Su Fire OS 5 l'accessibilità è l'unico modo per bloccare il tasto Home: apriamo
     * direttamente la schermata di sistema, così la configurazione iniziale non richiede
     * un PC. Al ritorno `onResume` aggiorna lo stato del servizio.
     */
    private fun openAccessibilitySettings() {
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(
                    this,
                    R.string.caregiver_home_guard_settings_failed,
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    /**
     * Il kiosk non è una gabbia: il caregiver deve poter tornare al sistema per
     * aggiornamenti o manutenzione. L'uscita sta dietro al PIN e chiede conferma,
     * così un tocco distratto non apre il launcher davanti all'anziano.
     */
    private fun confirmExitKiosk() {
        AlertDialog.Builder(this)
            .setTitle(R.string.caregiver_exit_title)
            .setMessage(R.string.caregiver_exit_message)
            .setNegativeButton(R.string.caregiver_cancel, null)
            .setPositiveButton(R.string.caregiver_exit_confirm) { _, _ -> exitToSystem() }
            .show()
    }

    /**
     * Sul Fire OS il launcher Amazon può essere disabilitato via ADB (vedi
     * `docs/provisioning.md` §5.1): in quel caso l'intent non risolve e si apre
     * Impostazioni, che resta sempre raggiungibile per la manutenzione.
     */
    private fun exitToSystem() {
        // Home Guard non deve riportare il tablet dentro 2ndCare mentre il familiare
        // usa Impostazioni o il launcher Amazon. La pausa scade da sola dopo 5 minuti.
        if (HomeGuardService.isEnabled(this)) {
            preferences.kioskPausedUntil = System.currentTimeMillis() + HomeGuardService.PAUSE_MILLIS
        }

        val targets = arrayOf(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .setPackage(FIRE_LAUNCHER_PACKAGE),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (target in targets) {
            try {
                startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
                return
            } catch (e: ActivityNotFoundException) {
                // Prova il fallback successivo.
            } catch (e: SecurityException) {
                // Un pacchetto disabilitato può rifiutare l'avvio: stesso fallback.
            }
        }
        Toast.makeText(this, R.string.caregiver_exit_failed, Toast.LENGTH_LONG).show()
    }

    // --- Foto ----------------------------------------------------------------

    @Suppress("DEPRECATION")
    private fun choosePhoto() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        try {
            startActivityForResult(intent, REQUEST_PHOTO)
        } catch (e: ActivityNotFoundException) {
            // Fire OS può non avere un'app per scegliere i file: il contatto si salva
            // comunque, con l'iniziale al posto della foto.
            showManageError(R.string.caregiver_no_picker)
        }
    }

    @Deprecated("Il risultato è gestito da onActivityResult per non aggiungere dipendenze.")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_PHOTO || resultCode != RESULT_OK) return

        val uri = data?.data ?: return
        pendingPhotoUri = uri
        binding.choosePhoto.setText(R.string.caregiver_photo_chosen)
        binding.formError.isVisible = false

        lifecycleScope.launch {
            val preview = loadPreview(uri)
            if (preview != null) {
                binding.photoPreview.setImageBitmap(preview)
                binding.photoPreview.isVisible = true
            }
        }
    }

    private suspend fun loadPreview(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            val options = BitmapFactory.Options().apply {
                inSampleSize = PhotoSampling.calculateInSampleSize(
                    bounds.outWidth,
                    bounds.outHeight,
                    PREVIEW_TARGET_PX,
                )
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        }
    }

    private companion object {
        const val REQUEST_PHOTO = 1
        const val REQUEST_CALL_PERMISSION = 2
        const val FIRE_LAUNCHER_PACKAGE = "com.amazon.firelauncher"
        const val MAX_ATTEMPTS = 5
        const val LOCK_MILLIS = 30_000L
        const val PHOTO_PREVIEW_DP = 64
        const val PREVIEW_TARGET_PX = 240
        const val DEFAULT_APPOINTMENT_HOUR = 9
        const val VALIDATION_ID = "validation"
    }
}
