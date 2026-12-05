package org.secondcare.launcher.data

import org.secondcare.launcher.core.Result
import java.io.File
import java.io.IOException

/**
 * Errore atteso del livello dati dei promemoria, con un motivo traducibile in UI.
 *
 * Il chiamante non vede mai questa eccezione: i repository la convertono in [Result] in
 * un solo punto.
 */
internal class ReminderDataException(
    val reason: Result.Reason,
    cause: Throwable? = null,
) : Exception(cause)

/**
 * Scrittura atomica di un piccolo file JSON: prima il `.tmp`, poi il rename.
 *
 * Un'interruzione a metà scrittura non può lasciare un JSON troncato al posto dei dati
 * buoni. Il fallback di cancellazione serve solo ai filesystem di test (Windows); su
 * Android il rename sovrascrive ed è atomico.
 */
internal object AtomicJsonFile {

    fun write(directory: File, fileName: String, content: String) {
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Cannot create ${directory.absolutePath}")
        }

        val target = File(directory, fileName)
        val temporary = File(directory, "$fileName.tmp")
        try {
            temporary.writeText(content, Charsets.UTF_8)
            replace(temporary, target)
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    private fun replace(temporary: File, target: File) {
        if (temporary.renameTo(target)) return

        if (target.exists() && !target.delete()) {
            throw IOException("Cannot delete ${target.absolutePath}")
        }
        if (!temporary.renameTo(target)) {
            throw IOException("Cannot replace ${target.absolutePath}")
        }
    }
}
