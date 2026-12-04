package org.secondcare.launcher.kiosk

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGuardPolicyTest {

    private val launchers = setOf("com.amazon.firelauncher", "com.android.launcher3")

    @Test
    fun `returns home when a system launcher is in front`() {
        assertTrue(
            HomeGuardPolicy.shouldReturnHome(
                foregroundPackage = "com.amazon.firelauncher",
                ownPackage = OWN_PACKAGE,
                launcherPackages = launchers,
                pausedUntil = 0L,
                now = 1_000L,
            ),
        )
    }

    @Test
    fun `never returns home when 2ndCare is already in front`() {
        assertFalse(
            HomeGuardPolicy.shouldReturnHome(
                foregroundPackage = OWN_PACKAGE,
                ownPackage = OWN_PACKAGE,
                launcherPackages = launchers,
                pausedUntil = 0L,
                now = 1_000L,
            ),
        )
    }

    @Test
    fun `ignores apps that are not launchers`() {
        assertFalse(
            HomeGuardPolicy.shouldReturnHome(
                foregroundPackage = "com.android.settings",
                ownPackage = OWN_PACKAGE,
                launcherPackages = launchers,
                pausedUntil = 0L,
                now = 1_000L,
            ),
        )
    }

    @Test
    fun `does not bring home over the SIP client during a call`() {
        assertFalse(
            HomeGuardPolicy.shouldReturnHome(
                foregroundPackage = "org.linphone",
                ownPackage = OWN_PACKAGE,
                launcherPackages = launchers,
                pausedUntil = 0L,
                now = 1_000L,
            ),
        )
    }

    @Test
    fun `ignores missing package names`() {
        assertFalse(
            HomeGuardPolicy.shouldReturnHome(
                foregroundPackage = null,
                ownPackage = OWN_PACKAGE,
                launcherPackages = launchers,
                pausedUntil = 0L,
                now = 1_000L,
            ),
        )
    }

    @Test
    fun `stays quiet during the caregiver pause`() {
        assertFalse(
            HomeGuardPolicy.shouldReturnHome(
                foregroundPackage = "com.amazon.firelauncher",
                ownPackage = OWN_PACKAGE,
                launcherPackages = launchers,
                pausedUntil = 2_000L,
                now = 1_000L,
            ),
        )
    }

    @Test
    fun `returns home once the pause has expired`() {
        assertTrue(
            HomeGuardPolicy.shouldReturnHome(
                foregroundPackage = "com.amazon.firelauncher",
                ownPackage = OWN_PACKAGE,
                launcherPackages = launchers,
                pausedUntil = 1_000L,
                now = 1_000L,
            ),
        )
    }

    private companion object {
        const val OWN_PACKAGE = "org.secondcare.launcher"
    }
}
