package org.secondcare.launcher.core

object WifiCallAddress {
    private val address = Regex(
        """sip:[A-Za-z0-9._~+\-]+@[A-Za-z0-9](?:[A-Za-z0-9.\-]*[A-Za-z0-9])?(?::[0-9]{1,5})?""",
    )

    fun isValid(value: String): Boolean = value.length <= 255 && address.matches(value)
}
