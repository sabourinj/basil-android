package com.basil.grocyscanner.domain.model

/**
 * A recipe's public link (Basil Server's /api/basil/recipes/{id}/share, feature "recipe_share"): anyone with
 * it can see the recipe and cook it, without signing in. [path] is the page on the server (/share/{token});
 * [url] the whole link at the server's Public address, null until the admin sets one.
 */
data class RecipeShare(
    val shared: Boolean,
    val token: String? = null,
    val path: String? = null,
    val url: String? = null,
) {
    /**
     * The whole link, as Basil Web makes it: at the server's public address, or the address this device reaches
     * the server at. Null when it isn't shared, or the server is known only by a name that isn't a web address.
     */
    fun link(serverUrl: String): String? {
        if (!shared) return null
        url?.takeIf { it.isNotBlank() }?.let { return it }
        val p = path?.takeIf { it.isNotBlank() } ?: return null
        val server = serverUrl.trim().trimEnd('/').removeSuffix("/api").trimEnd('/')
        if (!Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(server)) return null
        return server + (if (p.startsWith("/")) p else "/$p")
    }

    companion object {
        val NOT_SHARED = RecipeShare(shared = false)
    }
}
