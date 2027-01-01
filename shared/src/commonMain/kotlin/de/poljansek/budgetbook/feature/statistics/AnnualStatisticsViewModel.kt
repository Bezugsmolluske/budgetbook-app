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
import kotlin.math.abs

internal data class YearComparison(val base: Int, val target: Int)

internal data class CategoryChange(val id: String, val name: String, val base: Long, val target: Long) {
    val difference: Long get() = target - base
}

internal fun AnnualSummaryDto.categoryChanges(comparison: YearComparison): List<CategoryChange> {
    val base = years.firstOrNull { it.year == comparison.base }?.categories.orEmpty().associateBy { it.id }
    val target = years.firstOrNull { it.year == comparison.target }?.categories.orEmpty().associateBy { it.id }
    return years.asReversed().flatMap { it.categories }.distinctBy { it.id }.map { category ->
        CategoryChange(category.id, category.name, base[category.id]?.amount ?: 0L, target[category.id]?.amount ?: 0L)
    }.sortedWith(compareByDescending<CategoryChange> { abs(it.difference) }.thenByDescending { it.difference }.thenBy { it.name })
}

internal data class AnnualStatisticsState(
    val summary: AnnualSummaryDto? = null,
    val comparison: YearComparison? = null,
    val loading: Boolean = true,
    val error: String? = null,
)

class AnnualStatisticsViewModel(private val api: BudgetBookApi) : ViewModel() {
    private val _state = MutableStateFlow(AnnualStatisticsState())
    internal val state = _state.asStateFlow()
    private var extraYears = emptySet<Int>()
    private var loadJob: Job? = null

    fun refresh() {
        val summary = _state.value.summary
        val years = if (summary == null || extraYears.isEmpty()) emptySet()
        else (summary.currentYear - 2..summary.currentYear).toSet() + extraYears
        load(years)
    }

    fun addYear(year: Int) {
        extraYears = extraYears + year
        refresh()
    }

    fun removeYear(year: Int) {
        extraYears = extraYears - year
        refresh()
    }

    fun selectBase(year: Int) {
        val comparison = _state.value.comparison ?: return
        _state.value = _state.value.copy(comparison = comparison.copy(base = year))
    }

    fun selectTarget(year: Int) {
        val comparison = _state.value.comparison ?: return
        _state.value = _state.value.copy(comparison = comparison.copy(target = year))
    }

    private fun load(years: Set<Int>) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            try {
                val response = api.getAnnualSummary(years)
                val defaultYears = (response.currentYear - 2..response.currentYear).toSet()
                val summary = if (years.isEmpty() || years.containsAll(defaultYears)) response
                else api.getAnnualSummary(defaultYears + extraYears)
                val available = summary.years.map { it.year }.toSet()
                val defaultComparison = YearComparison(summary.currentYear - 2, summary.currentYear - 1)
                val comparison = _state.value.comparison?.takeIf { it.base in available && it.target in available }
                    ?: defaultComparison
                _state.value = AnnualStatisticsState(summary, comparison, loading = false)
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
