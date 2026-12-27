package de.poljansek.budgetbook.feature.transactions

import de.poljansek.budgetbook.core.network.dto.BookType
import de.poljansek.budgetbook.core.network.dto.CategoryRefDto
import de.poljansek.budgetbook.core.network.dto.TransactionDto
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

    @Test
    fun transactionsSortWithLatestDateAndCreationTimeFirst() {
        val category = CategoryRefDto(id = "cat-1", name = "Food", type = BookType.EXPENSE)
        val oldest = TransactionDto(
            id = "tx-1",
            date = "2026-12-01",
            description = "Oldest",
            amount = 500,
            type = BookType.EXPENSE,
            category = category,
            createdAt = "2026-12-01T10:00:00Z",
        )
        val sameDayEarlier = TransactionDto(
            id = "tx-2",
            date = "2026-12-27",
            description = "Morning",
            amount = 1000,
            type = BookType.EXPENSE,
            category = category,
            createdAt = "2026-12-27T08:00:00Z",
        )
        val sameDayLater = TransactionDto(
            id = "tx-3",
            date = "2026-12-27",
            description = "Afternoon",
            amount = 1500,
            type = BookType.EXPENSE,
            category = category,
            createdAt = "2026-12-27T14:30:00Z",
        )

        val sorted = listOf(oldest, sameDayEarlier, sameDayLater).sortedLatestFirst()
        assertEquals(listOf("tx-3", "tx-2", "tx-1"), sorted.map { it.id })
    }
}
