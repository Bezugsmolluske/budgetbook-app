package de.poljansek.budgetbook.core.config

object AppConfig {
    const val DEFAULT_CURRENCY: String = "EUR"

    fun isProd(): Boolean = BuildConfig.FLAVOR.equals("prod", ignoreCase = true)

    fun flavorDefaultBaseUrl(): String {
        if (isProd()) {
            return resolvePlatformBaseUrl(BuildConfig.PROD_BASE_URL)
        }
        return "http://${loopbackHost()}:8080"
    }

    fun normalizeBaseUrl(rawUrl: String): String = resolvePlatformBaseUrl(rawUrl)
}
