package com.example.core.security

import java.net.URI

/**
 * Pure-Kotlin validator for external URLs opened via ACTION_VIEW intents.
 * Enforces HTTPS-only links with a valid host and rejects embedded credentials,
 * control characters, and dangerous schemes such as javascript:, file:, content:, or intent:.
 */
object UrlValidator {
    private const val MAX_URL_LENGTH = 2048

    fun isSafeHttpsUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val trimmed = rawUrl.trim()
        if (trimmed.length > MAX_URL_LENGTH) return false
        if (trimmed.any { it.isISOControl() || it.isWhitespace() }) return false
        val parsed = try {
            URI(trimmed)
        } catch (_: Throwable) {
            return false
        }
        val scheme = parsed.scheme?.lowercase() ?: return false
        if (scheme != "https") return false
        if (!parsed.rawUserInfo.isNullOrEmpty()) return false
        val host = parsed.host?.trim().orEmpty()
        if (host.isEmpty() || host.contains("..") || host.any { it.isWhitespace() }) return false
        return true
    }

    fun sanitizeHttpsUrlOrNull(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim().orEmpty()
        return trimmed.takeIf { isSafeHttpsUrl(it) }
    }
}
