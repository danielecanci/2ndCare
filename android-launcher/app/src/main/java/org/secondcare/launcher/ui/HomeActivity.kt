package org.secondcare.launcher.ui

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.secondcare.launcher.R
import org.secondcare.launcher.databinding.ActivityHomeBinding

/**
 * Schermata unica della Fase 1 (AGENTS.md §8).
 *
 * Regole rispettate in questo file:
 * - un solo livello di navigazione, nessuna gesture obbligatoria;
 * - touch target da 120 dp, testo da 28 sp (vedi `styles.xml` / `dimens.xml`);
 * - nessuna logica di business: solo rendering e inoltro degli eventi.
 */
class HomeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHomeBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityHomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Fase 1: le tre azioni sono segnaposto deliberati, non funzionalità finte.
        val actions = listOf(binding.actionCall, binding.actionReminders, binding.actionHelp)
        actions.forEach { button ->
            button.setOnClickListener { showPlaceholder() }
        }
    }

    private fun showPlaceholder() {
        Toast.makeText(this, R.string.action_unavailable, Toast.LENGTH_SHORT).show()
    }
}
