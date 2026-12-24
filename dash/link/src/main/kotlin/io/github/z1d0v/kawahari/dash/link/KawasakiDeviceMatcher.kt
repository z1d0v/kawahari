package io.github.z1d0v.kawahari.dash.link

/**
 * Single source of truth for identifying Kawasaki / Bosch mySPIN instrument dashes
 * across Bluetooth Classic bonding, ACL broadcast events, and Wi-Fi Direct peer discovery.
 */
object KawasakiDeviceMatcher {

    private val KNOWN_TOKENS = listOf(
        "Kawasaki",
        "Ninja",
        "ICC",
        "mySPIN",
        "SPIN",
        "H2",
    )

    fun isKawasakiDashName(name: String?): Boolean {
        val trimmed = name?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        return KNOWN_TOKENS.any { token -> trimmed.contains(token, ignoreCase = true) }
    }
}
