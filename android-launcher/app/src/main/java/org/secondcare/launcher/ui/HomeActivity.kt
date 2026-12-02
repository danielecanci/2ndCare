package org.secondcare.launcher.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Space
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import org.secondcare.launcher.R
import org.secondcare.launcher.core.Graph
import org.secondcare.launcher.core.Limits
import org.secondcare.launcher.core.Result
import org.secondcare.launcher.core.TapCounter
import org.secondcare.launcher.databinding.ActivityHomeBinding
import org.secondcare.launcher.databinding.ItemContactBinding
import org.secondcare.launcher.domain.Contact

/**
 * Schermata unica della Fase 1 (AGENTS.md §7, §8).
 *
 * Contiene solo rendering e inoltro di eventi: chi legge salva, chi chiama compone il
 * numero. La griglia mostra al massimo [Limits.MAX_CONTACTS] contatti; il resto della
 * rubrica non esiste, per scelta, non per un limite tecnico.
 *
 * L'accesso caregiver (5 tap nell'angolo in basso a destra) è volutamente invisibile:
 * non ha `contentDescription` e non è raggiungibile da TalkBack, così l'anziano non ci
 * finisce per errore.
 */
class HomeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHomeBinding
    private val photoCache by lazy { PhotoCache(Graph.contactPhotoStore) }
    private val cornerTaps = TapCounter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityHomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.cornerEscape.setOnClickListener {
            if (cornerTaps.register(SystemClock.elapsedRealtime())) {
                startActivity(Intent(this, CaregiverActivity::class.java))
            }
        }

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

    private fun renderContacts(contacts: List<Contact>) {
        binding.contactGrid.removeAllViews()

        val visible = contacts.take(Limits.MAX_CONTACTS)
        binding.contactGrid.isVisible = visible.isNotEmpty()
        binding.emptyState.isVisible = visible.isEmpty()

        visible.chunked(COLUMNS).forEach { row ->
            val rowView = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                )
            }

            row.forEach { contact -> rowView.addView(createTile(contact, rowView).root) }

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
        // TalkBack: "Chiama Maria", non solo "Maria".
        tile.root.contentDescription = getString(R.string.contact_call_description, contact.name)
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

    private fun dial(contact: Contact) {
        // ACTION_DIAL non richiede permessi e funziona anche senza modulo telefonico;
        // su un Fire senza dialer l'assenza dell'app viene gestita, non nascosta.
        val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", contact.phoneNumber, null))
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            showMessage(R.string.contact_call_failed)
        }
    }

    private fun showMessage(resId: Int) {
        Toast.makeText(this, resId, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val COLUMNS = 2
        const val PHOTO_TARGET_DP = 120
    }
}
