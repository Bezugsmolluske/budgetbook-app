package de.poljansek.budgetbook.feature.statistics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.poljansek.budgetbook.core.network.ApiException
import de.poljansek.budgetbook.core.network.BudgetBookApi
import de.poljansek.budgetbook.core.network.dto.AnnualSummaryDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class YearComparison(val base: Int, val target: Int)

internal data class CategoryChange(val id: String, val name: String, val base: Long, val target: Long) {
    val difference: Long get() = target - base
}

internal fun AnnualSummaryDto.categoryChanges(comparison: YearComparison): List<CategoryChange> {
    val base = years.firstOrNull { it.year == comparison.base }?.categories.orEmpty().associateBy { it.id }
    val target = years.firstOrNull { it.year == comparison.target }?.categories.orEmpty().associateBy { it.id }
    return years.asReversed().flatMap { it.categories }.distinctBy { it.id }.map { category ->
        CategoryChange(category.id, category.name, base[category.id]?.amount ?: 0L, target[category.id]?.amount ?: 0L)
    }.sortedWith(compareByDescending<CategoryChange> { it.difference }.thenBy { it.name })
}

internal data class AnnualStatisticsState(
    val summary: AnnualSummaryDto? = null,
    val comparison: YearComparison? = null,
    val chartYears: Set<Int> = emptySet(),
    val loading: Boolean = true,
    val error: String? = null,
)

class AnnualStatisticsViewModel(private val api: BudgetBookApi) : ViewModel() {
    private val _state = MutableStateFlow(AnnualStatisticsState())
    internal val state = _state.asStateFlow()
    private var loadJob: Job? = null

    fun addYear(year: Int) = updateSelection(_state.value.copy(chartYears = _state.value.chartYears + year))

    fun removeYear(year: Int) = updateSelection(_state.value.copy(chartYears = _state.value.chartYears - year))

    fun selectBase(year: Int) {
        val current = _state.value
        val comparison = current.comparison ?: return
        if (year != comparison.target) updateSelection(current.copy(comparison = comparison.copy(base = year)))
    }

    fun selectTarget(year: Int) {
        val current = _state.value
        val comparison = current.comparison ?: return
        if (year != comparison.base) updateSelection(current.copy(comparison = comparison.copy(target = year)))
    }

    private fun updateSelection(selection: AnnualStatisticsState) {
        _state.value = selection
        val loadedYears = selection.summary?.years.orEmpty().map { it.year }.toSet()
        if (selection.loading || !loadedYears.containsAll(selection.requestedYears())) refresh()
    }

    fun refresh() {
        val selection = _state.value
        val years = selection.requestedYears()
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.value = selection.copy(loading = true, error = null)
            try {
                val response = api.getAnnualSummary(years)
                val defaultYears = (response.currentYear - 2..response.currentYear).toSet()
                val extraYears = selection.chartYears.filter { it < (selection.summary?.currentYear ?: response.currentYear) - 2 }
                val chartYears = defaultYears + extraYears
                val comparison = selection.comparison
                    ?: YearComparison(response.currentYear - 2, response.currentYear - 1)
                val requiredYears = chartYears + comparison.base + comparison.target
                val summary = if (response.years.map { it.year }.containsAll(requiredYears)) response
                else api.getAnnualSummary(requiredYears)
                _state.value = AnnualStatisticsState(summary, comparison, chartYears, loading = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val message = if (error is ApiException && error.statusCode == 404) {
                    "Der Jahresvergleich benötigt ein aktuelles Backend."
                } else {
                    error.message ?: "Fehler"
                }
                _state.value = _state.value.copy(loading = false, error = message)
            }
        }
    }
}

private fun AnnualStatisticsState.requestedYears(): Set<Int> =
    comparison?.let { chartYears + it.base + it.target } ?: chartYears
