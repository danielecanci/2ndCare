package org.secondcare.launcher.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.secondcare.launcher.core.Result
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

/**
 * Foto dei contatti su disco, dentro la cartella privata dell'app.
 *
 * Le foto originali non vengono mai conservate: alla scelta si decodifica con
 * `inSampleSize`, si riduce a [MAX_STORED_PX] sul lato lungo e si salva in JPEG. Su 1 GB di
 * RAM e 300 MB di storage è l'unico modo sostenibile (AGENTS.md §6).
 *
 * Tutte le operazioni sono su [ioDispatcher]: una foto da 12 MP decodificata sul main
 * thread produrrebbe un ANR su Fire OS 5.
 */
class ContactPhotoStore(
    private val directory: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    /**
     * Salva la foto e restituisce il **nome file** (non il percorso), che è ciò che finisce
     * in `Contact.photoPath`.
     */
    suspend fun save(bytes: ByteArray): Result<String> = withContext(ioDispatcher) {
        try {
            Result.Success(store(bytes))
        } catch (e: ContactDataException) {
            Result.Failure(e.reason, e)
        } catch (e: IOException) {
            Result.Failure(Result.Reason.STORAGE, e)
        }
    }

    /**
     * Decodifica la foto a una dimensione compatibile con la cella. Restituisce `null` se
     * il file non esiste o non è decodificabile: la UI mostrerà l'iniziale, non un crash.
     */
    suspend fun load(fileName: String, targetPx: Int): Bitmap? = withContext(ioDispatcher) {
        val file = resolve(fileName)
        if (!file.exists()) return@withContext null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        val options = BitmapFactory.Options().apply {
            inSampleSize = PhotoSampling.calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetPx)
            // 16 bit per pixel: metà della RAM di ARGB_8888, indistinguibile su una foto.
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(file.absolutePath, options)
    }

    /** Elimina una foto rimasta orfana (contatto non salvato, oppure contatto rimosso). */
    fun delete(fileName: String) {
        resolve(fileName).delete()
    }

    private fun store(bytes: ByteArray): String {
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Cannot create ${directory.absolutePath}")
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw ContactDataException(Result.Reason.CORRUPTED)
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = PhotoSampling.calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_STORED_PX)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
            ?: throw ContactDataException(Result.Reason.CORRUPTED)

        val scaled = scaleDown(decoded, MAX_STORED_PX)
        val target = File(directory, "${UUID.randomUUID()}.jpg")
        val written = try {
            FileOutputStream(target).use { output ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
            }
        } finally {
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
        }

        if (!written) {
            target.delete()
            throw IOException("Cannot encode ${target.absolutePath}")
        }
        return target.name
    }

    private fun scaleDown(source: Bitmap, maxSide: Int): Bitmap {
        val longest = maxOf(source.width, source.height)
        if (longest <= maxSide) return source

        val ratio = maxSide.toFloat() / longest
        val width = (source.width * ratio).toInt().coerceAtLeast(1)
        val height = (source.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }

    /**
     * Il nome arriva dal JSON: `File(fileName).name` impedisce che un file manomesso
     * faccia leggere o cancellare percorsi fuori dalla cartella delle foto.
     */
    private fun resolve(fileName: String): File = File(directory, File(fileName).name)

    companion object {
        /** Lato lungo conservato su disco: sufficiente per una cella e per il futuro web. */
        const val MAX_STORED_PX: Int = 512

        private const val JPEG_QUALITY = 80
    }
}
