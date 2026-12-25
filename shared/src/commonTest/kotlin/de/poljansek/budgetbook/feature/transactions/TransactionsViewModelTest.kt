package de.poljansek.budgetbook.feature.transactions

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class TransactionsViewModelTest {
    @Test
    fun initialStateDefaultsToCurrentMonthAndYear() {
        val state = initialTransactionsUiState(LocalDate(2026, 12, 25))
        assertEquals(12, state.month)
        assertEquals(2026, state.year)
        assertEquals("2026-01-01", state.startDate)
        assertEquals("2026-12-31", state.endDate)
    }
}
