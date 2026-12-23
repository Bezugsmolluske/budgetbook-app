package de.poljansek.budgetbook.core.config

internal expect fun resolvePlatformBaseUrl(rawUrl: String): String

internal fun resolveRelativeBaseUrl(rawUrl: String, origin: String): String {
    val cleaned = rawUrl.trim().trimEnd('/')
    if (cleaned.startsWith("/")) {
        return "${origin.trim().trimEnd('/')}$cleaned"
    }
    return cleaned
}
