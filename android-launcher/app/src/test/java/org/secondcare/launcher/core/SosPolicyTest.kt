package org.secondcare.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SosPolicyTest {

    @Test
    fun `hold is required without a screen reader`() {
        assertTrue(SosPolicy.requiresHold(touchExplorationEnabled = false))
    }

    @Test
    fun `hold is skipped with talkback`() {
        assertFalse(SosPolicy.requiresHold(touchExplorationEnabled = true))
    }
}
