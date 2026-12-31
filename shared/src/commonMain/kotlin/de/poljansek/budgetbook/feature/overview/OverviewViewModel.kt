package de.poljansek.budgetbook.feature.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.poljansek.budgetbook.core.network.BudgetBookApi
import de.poljansek.budgetbook.core.network.dto.SummaryBucketDto
import de.poljansek.budgetbook.core.network.dto.TransactionSummaryDto
import de.poljansek.budgetbook.core.ui.currentLocalDate
import de.poljansek.budgetbook.core.ui.monthEnd
import de.poljansek.budgetbook.core.ui.monthStart
import de.poljansek.budgetbook.core.ui.yearChoices
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

data class YearlyOverviewUi(
    val year: Int,
    val expensesSum: Long,
    val savingsSum: Long,
    val incomesSum: Long,
    val sum: Long,
    val currency: String,
    val months: List<MonthlyOverviewUi>,
)

data class MonthlyOverviewUi(
    val month: Int,
    val expenses: Long,
    val savings: Long,
    val incomes: Long,
    val sum: Long,
    val currency: String,
)

data class OverviewUiState(
    val loading: Boolean = true,
    val selectedYear: Int = currentLocalDate().year,
    val availableYears: List<Int> = yearChoices(selectedYear),
    val overview: YearlyOverviewUi? = null,
    val error: String? = null,
)

internal fun initialOverviewUiState(today: LocalDate = currentLocalDate()): OverviewUiState =
    OverviewUiState(
        selectedYear = today.year,
        availableYears = yearChoices(today.year),
    )

class OverviewViewModel(
    private val api: BudgetBookApi,
) : ViewModel() {
    private val _state = MutableStateFlow(initialOverviewUiState())
    val state: StateFlow<OverviewUiState> = _state.asStateFlow()
    private var refreshJob: Job? = null
    private var inFlightYear: Int? = null

    init {
        refresh()
    }

    fun selectYear(year: Int) {
        val current = _state.value
        if (year == current.selectedYear && current.error == null && (current.overview != null || current.loading)) {
            return
        }
        _state.value = current.copy(selectedYear = year, overview = null, error = null)
        refresh()
    }

    fun refresh() {
        val targetYear = _state.value.selectedYear
        if (refreshJob?.isActive == true && inFlightYear == targetYear) return
        refreshJob?.cancel()
        inFlightYear = targetYear
        refreshJob = viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            val from = monthStart(targetYear, 1)
            val to = monthEnd(targetYear, 12)
            runCatching { api.getSummary(from = from, to = to).toYearly().firstOrNull { it.year == targetYear } }
                .onSuccess { yearly ->
                    if (_state.value.selectedYear == targetYear) {
                        _state.value = _state.value.copy(loading = false, overview = yearly, error = null)
                    }
                }
                .onFailure { failure ->
                    if (failure is CancellationException) throw failure
                    if (_state.value.selectedYear == targetYear) {
                        _state.value = _state.value.copy(loading = false, error = failure.message ?: "Fehler")
                    }
                }
        }
    }
}

internal fun TransactionSummaryDto.toYearly(): List<YearlyOverviewUi> =
    buckets.groupBy { it.period.take(4).toInt() }
        .map { (year, monthBuckets) ->
            YearlyOverviewUi(
                year = year,
                expensesSum = monthBuckets.sumOf { it.expenses - it.savings },
                savingsSum = monthBuckets.sumOf { it.savings },
                incomesSum = monthBuckets.sumOf { it.incomes },
                sum = monthBuckets.sumOf { it.net },
                currency = currency,
                months = monthBuckets.sortedBy { it.period }.map { it.toMonth(currency) },
            )
        }
        .sortedByDescending { it.year }

private fun SummaryBucketDto.toMonth(currency: String) = MonthlyOverviewUi(
    month = period.takeLast(2).toInt(),
    expenses = expenses - savings,
    savings = savings,
    incomes = incomes,
    sum = net,
    currency = currency,
)
