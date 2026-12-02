package org.secondcare.launcher.data

/**
 * Calcolo di `inSampleSize` per [android.graphics.BitmapFactory]. Logica pura, testabile
 * sulla JVM (AGENTS.md §6: "inSampleSize calcolato sul target").
 */
object PhotoSampling {

    /**
     * Potenza di 2 più grande che lascia **entrambi** i lati ancora sopra al target.
     *
     * È l'algoritmo classico di Android: dimezzare finché non si scende sotto il target
     * evita di perdere definizione su foto molto allungate, dove usare il solo lato lungo
     * produrrebbe un lato corto illeggibile.
     */
    fun calculateInSampleSize(sourceWidth: Int, sourceHeight: Int, targetSize: Int): Int {
        if (sourceWidth <= 0 || sourceHeight <= 0 || targetSize <= 0) return 1

        var sample = 1
        while (sourceWidth / (sample * 2) >= targetSize && sourceHeight / (sample * 2) >= targetSize) {
            sample *= 2
        }
        return sample
    }
}
