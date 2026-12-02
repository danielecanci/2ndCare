package org.secondcare.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoSamplingTest {

    @Test
    fun `a small image is not sampled`() {
        assertEquals(1, PhotoSampling.calculateInSampleSize(100, 100, 512))
        assertEquals(1, PhotoSampling.calculateInSampleSize(512, 512, 512))
    }

    @Test
    fun `a 12 megapixel photo is sampled for a 512 px target`() {
        assertEquals(4, PhotoSampling.calculateInSampleSize(4000, 3000, 512))
    }

    @Test
    fun `a 12 megapixel photo is sampled aggressively for a 120 px cell`() {
        assertEquals(16, PhotoSampling.calculateInSampleSize(4000, 3000, 120))
    }

    @Test
    fun `the result is always a power of two`() {
        listOf(1, 2, 3, 4, 5, 8, 16, 32).forEach { sample ->
            val result = PhotoSampling.calculateInSampleSize(4000, 3000, 4000 / sample)
            assertEquals(0, result and (result - 1))
        }
    }

    @Test
    fun `degenerate sizes fall back to no sampling`() {
        assertEquals(1, PhotoSampling.calculateInSampleSize(0, 3000, 512))
        assertEquals(1, PhotoSampling.calculateInSampleSize(-1, 3000, 512))
        assertEquals(1, PhotoSampling.calculateInSampleSize(4000, 3000, 0))
    }
}
