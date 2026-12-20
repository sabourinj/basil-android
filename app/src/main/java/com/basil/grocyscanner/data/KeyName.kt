package com.basil.grocyscanner.data

/**
 * A phone paired by scanning Basil Web's code gets a key named "Phone · <date>". Once paired, the app
 * sends this device's name so the key reads "Pixel 8" in Basil Web and the server's admin page
 * (Basil Server's PUT /api/basil/me/key). The server only renames a key it named itself, so a name
 * someone typed stays.
 */
object KeyName {
    /** Holds the last characters of the key whose name was sent, so it's sent once per key. */
    const val PREF_NAMED = "KEY_NAME_SENT"

    /** The name the user gave this phone in Settings, or else its maker and model ("Google Pixel 8"). */
    fun deviceName(userName: String?, manufacturer: String?, model: String?): String {
        userName?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val m = model?.trim().orEmpty()
        val maker = manufacturer?.trim().orEmpty().replaceFirstChar { it.uppercase() }
        return when {
            m.isEmpty() -> maker.ifEmpty { "Phone" }
            maker.isEmpty() || m.startsWith(maker, ignoreCase = true) -> m
            else -> "$maker $m"
        }
    }

    /** What's saved for [token], so a new key (a new pairing) is named again. */
    fun marker(token: String): String = token.takeLast(4)
}
