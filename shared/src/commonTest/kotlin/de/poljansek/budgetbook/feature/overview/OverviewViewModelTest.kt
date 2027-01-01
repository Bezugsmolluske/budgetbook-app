package de.poljansek.budgetbook.feature.overview

import de.poljansek.budgetbook.core.network.BudgetBookApi
import de.poljansek.budgetbook.core.network.dto.AnnualSummaryDto
import de.poljansek.budgetbook.core.network.dto.BackupRestoreDto
import de.poljansek.budgetbook.core.network.dto.BookType
import de.poljansek.budgetbook.core.network.dto.CategoryDto
import de.poljansek.budgetbook.core.network.dto.CategoryDtoCreate
import de.poljansek.budgetbook.core.network.dto.SummaryBucketDto
import de.poljansek.budgetbook.core.network.dto.TransactionDto
import de.poljansek.budgetbook.core.network.dto.TransactionSummaryDto
import de.poljansek.budgetbook.core.network.dto.TransactionWriteDto
import de.poljansek.budgetbook.core.network.dto.TransactionsDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

@OptIn(ExperimentalCoroutinesApi::class)
class OverviewViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialStateUsesGivenYearAndChoicesDownTo2018() {
        val state = initialOverviewUiState(LocalDate(2027, 1, 15))
        assertEquals(2027, state.selectedYear)
        assertEquals((2027 downTo 2018).toList(), state.availableYears)
    }

    @Test
    fun initialLoadFetchesOnlySelectedYearAndSwitchingYearFetchesTargetYear() = runTest(testDispatcher) {
        val requestedRanges = mutableListOf<Pair<String?, String?>>()
        val api = object : FakeSummaryApi() {
            override suspend fun getSummary(
                from: String?,
                to: String?,
                type: BookType?,
                categoryId: String?,
            ): TransactionSummaryDto {
                requestedRanges += from to to
                val year = from?.take(4) ?: "2026"
                return TransactionSummaryDto(
                    from = from.orEmpty(),
                    to = to.orEmpty(),
                    expensesTotal = 1000,
                    incomesTotal = 2500,
                    net = 1500,
                    mean = 1500,
                    currency = "EUR",
                    buckets = listOf(
                        SummaryBucketDto(
                            period = "$year-01",
                            expenses = 1000,
                            incomes = 2500,
                            net = 1500,
                            savings = 400,
                        ),
                    ),
                )
            }
        }

        val viewModel = OverviewViewModel(api)
        advanceUntilIdle()

        val initialYear = viewModel.state.value.selectedYear
        assertEquals<List<Pair<String?, String?>>>(
            listOf("$initialYear-01-01" to "$initialYear-12-31"),
            requestedRanges,
        )
        assertFalse(viewModel.state.value.loading)
        assertEquals(initialYear, viewModel.state.value.overview?.year)

        viewModel.selectYear(2024)
        advanceUntilIdle()

        assertEquals(2024, viewModel.state.value.selectedYear)
        assertEquals<Pair<String?, String?>>("2024-01-01" to "2024-12-31", requestedRanges.last())
        val overview = assertNotNull(viewModel.state.value.overview)
        assertEquals(2024, overview.year)
        assertEquals(600L, overview.expensesSum)
        assertEquals(400L, overview.savingsSum)
        assertEquals(1500L, overview.sum)
        assertEquals(600L, overview.months.single().expenses)
        assertEquals(400L, overview.months.single().savings)
    }
}

private abstract class FakeSummaryApi : BudgetBookApi {
    override suspend fun getAnnualSummary(years: Set<Int>): AnnualSummaryDto = error("unused")

    override suspend fun getTransactions(
        from: String?,
        to: String?,
        type: BookType?,
        categoryId: String?,
    ): TransactionsDto = error("unused")

    override suspend fun getTransaction(id: String): TransactionDto = error("unused")
    override suspend fun createTransaction(body: TransactionWriteDto): TransactionDto = error("unused")
    override suspend fun updateTransaction(id: String, body: TransactionWriteDto): TransactionDto = error("unused")
    override suspend fun deleteTransaction(id: String) = error("unused")
    override suspend fun getCategories(type: BookType?): List<CategoryDto> = error("unused")
    override suspend fun createCategory(body: CategoryDtoCreate): CategoryDto = error("unused")
    override suspend fun updateCategory(id: String, body: CategoryDto): CategoryDto = error("unused")
    override suspend fun deleteCategory(id: String) = error("unused")
    override suspend fun downloadJsonBackup(): ByteArray = error("unused")
    override suspend fun downloadCsvBackup(): ByteArray = error("unused")
    override suspend fun restoreJsonBackup(bytes: ByteArray, fileName: String): BackupRestoreDto = error("unused")
    override suspend fun restoreCsvBackup(bytes: ByteArray, fileName: String): BackupRestoreDto = error("unused")
}
