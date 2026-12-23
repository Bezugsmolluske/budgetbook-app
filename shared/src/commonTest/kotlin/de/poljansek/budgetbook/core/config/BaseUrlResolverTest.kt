package de.poljansek.budgetbook.core.config

import kotlin.test.Test
import kotlin.test.assertEquals

class BaseUrlResolverTest {
    @Test
    fun resolvesRelativeApiPathAgainstOrigin() {
        assertEquals(
            "http://budgetbook-pi.local/api",
            resolveRelativeBaseUrl("/api", "http://budgetbook-pi.local"),
        )
    }

    @Test
    fun stripsTrailingSlashesWhenResolvingRelativePath() {
        assertEquals(
            "http://192.168.178.10/api",
            resolveRelativeBaseUrl(" /api/ ", "http://192.168.178.10/"),
        )
    }

    @Test
    fun preservesAbsoluteUrlWithoutUsingOrigin() {
        assertEquals(
            "http://192.168.178.10:8080/api",
            resolveRelativeBaseUrl("http://192.168.178.10:8080/api/", "http://other.local"),
        )
    }
}
