package de.poljansek.budgetbook.core.config

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

@OptIn(ExperimentalWasmJsInterop::class)
private fun windowOrigin(): String = js("window.location.origin")

internal actual fun resolvePlatformBaseUrl(rawUrl: String): String =
    resolveRelativeBaseUrl(rawUrl, windowOrigin())
