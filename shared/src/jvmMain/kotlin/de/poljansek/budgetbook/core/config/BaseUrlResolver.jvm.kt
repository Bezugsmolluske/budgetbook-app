package de.poljansek.budgetbook.core.config

internal actual fun resolvePlatformBaseUrl(rawUrl: String): String = rawUrl.trim().trimEnd('/')
