package com.basil.grocyscanner.data.remote

object GrocyQrParser {

    sealed interface ParseResult {
        data class Success(
            val normalizedServerUrl: String,
            val apiKey: String,
            val isCleartextHttp: Boolean,
        ) : ParseResult

        data class Error(val message: String) : ParseResult
    }

    /**
     * Parses a Grocy "Manage API keys" QR code payload (`<API-Url>|<API-Key>`).
     * Never includes the API key in returned error messages.
     */
    fun parse(rawQrPayload: String): ParseResult {
        val trimmed = rawQrPayload.trim()
        if (trimmed.isEmpty()) {
            return ParseResult.Error("Empty QR code scanned.")
        }

        val pipeIndex = trimmed.indexOf('|')
        if (pipeIndex <= 0 || pipeIndex >= trimmed.lastIndex) {
            return ParseResult.Error(
                "Not an API key QR code. Show one on Basil Server's admin page (or in Grocy's Manage API keys).",
            )
        }

        val rawUrl = trimmed.substring(0, pipeIndex).trim()
        val rawKey = trimmed.substring(pipeIndex + 1).trim()

        if (rawKey.isBlank() || rawKey.contains('|') || rawKey.any { it.isWhitespace() }) {
            return ParseResult.Error(
                "The API key in this QR code looks invalid. Try creating a new key.",
            )
        }

        return when (val validated = GrocyUrlValidator.validateAndNormalize(rawUrl)) {
            is GrocyUrlValidator.ValidationResult.Valid -> ParseResult.Success(
                normalizedServerUrl = validated.normalizedBaseUrl,
                apiKey = rawKey,
                isCleartextHttp = validated.isCleartextHttp,
            )

            is GrocyUrlValidator.ValidationResult.Invalid -> ParseResult.Error(
                "Invalid server URL in QR code: ${validated.reason}",
            )
        }
    }
}
