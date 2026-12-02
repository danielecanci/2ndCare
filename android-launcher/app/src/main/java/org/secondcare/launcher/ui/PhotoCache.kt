package org.secondcare.launcher.ui

import android.graphics.Bitmap
import android.util.LruCache
import org.secondcare.launcher.data.ContactPhotoStore

/**
 * Cache delle foto decodificate, dimensionata **in byte** e non in elementi
 * (AGENTS.md §6): sei foto RGB_565 a dimensione cella occupano meno di 1 MB, ma una foto
 * in formato sbagliato non deve poter svuotare l'heap da 192 MB.
 */
class PhotoCache(
    private val store: ContactPhotoStore,
    maxBytes: Int = DEFAULT_MAX_BYTES,
) {

    private val cache = object : LruCache<String, Bitmap>(maxBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    suspend fun get(fileName: String, targetPx: Int): Bitmap? {
        val key = "$fileName@$targetPx"
        cache.get(key)?.let { return it }

        val bitmap = store.load(fileName, targetPx) ?: return null
        cache.put(key, bitmap)
        return bitmap
    }

    companion object {
        /** 2 MB: circa otto foto della cella della home, con margine. */
        const val DEFAULT_MAX_BYTES: Int = 2 * 1024 * 1024
    }
}
