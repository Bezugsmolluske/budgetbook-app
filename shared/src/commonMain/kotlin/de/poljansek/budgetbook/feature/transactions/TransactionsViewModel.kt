package de.poljansek.budgetbook.feature.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.poljansek.budgetbook.core.network.BudgetBookApi
import de.poljansek.budgetbook.core.network.dto.CategoryDto
import de.poljansek.budgetbook.core.network.dto.TransactionDto
import de.poljansek.budgetbook.core.network.dto.TransactionsDto
import de.poljansek.budgetbook.core.ui.currentLocalDate
import de.poljansek.budgetbook.core.ui.monthEnd
import de.poljansek.budgetbook.core.ui.monthStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

enum class TransactionFilterMode { MonthYear, DateRange }

const val ALL_CATEGORIES_LABEL = "Alle"

data class TransactionsUiState(
    val loading: Boolean = true,
    val data: TransactionsDto? = null,
    val categories: List<CategoryDto> = emptyList(),
    val month: Int = currentLocalDate().month.number,
    val year: Int = currentLocalDate().year,
    val categoryId: String? = null,
    val mode: TransactionFilterMode = TransactionFilterMode.MonthYear,
    val startDate: String = "${currentLocalDate().year}-01-01",
    val endDate: String = "${currentLocalDate().year}-12-31",
    val error: String? = null,
)

internal fun initialTransactionsUiState(today: LocalDate = currentLocalDate()): TransactionsUiState =
    TransactionsUiState(
        month = today.month.number,
        year = today.year,
        startDate = "${today.year}-01-01",
        endDate = "${today.year}-12-31",
    )

class TransactionsViewModel(
    private val api: BudgetBookApi,
) : ViewModel() {
    private val _state = MutableStateFlow(initialTransactionsUiState())
    val state: StateFlow<TransactionsUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun setMonth(month: Int) {
        _state.value = _state.value.copy(month = month)
        refresh()
    }

    fun setYear(year: Int) {
        _state.value = _state.value.copy(year = year)
        refresh()
    }

    fun setCategory(category: CategoryDto?) {
        _state.value = _state.value.copy(categoryId = category?.id)
        refresh()
    }

    fun setMode(mode: TransactionFilterMode) {
        _state.value = _state.value.copy(mode = mode)
        refresh()
    }

    fun setDateRange(start: String, end: String) {
        _state.value = _state.value.copy(startDate = start, endDate = end)
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val current = _state.value
            _state.value = current.copy(loading = true, error = null)
            runCatching {
                val categories = api.getCategories()
                val (from, to) = if (current.mode == TransactionFilterMode.DateRange) {
                    current.startDate to current.endDate
                } else {
                    monthStart(current.year, current.month) to monthEnd(current.year, current.month)
                }
                val data = api.getTransactions(from = from, to = to, categoryId = current.categoryId)
                categories to data.copy(items = data.items.sortedLatestFirst())
            }.onSuccess { (categories, data) ->
                _state.value = _state.value.copy(loading = false, categories = categories, data = data)
            }.onFailure {
                _state.value = _state.value.copy(loading = false, error = it.message ?: "Fehler")
            }
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            runCatching { api.deleteTransaction(id) }
                .onSuccess { refresh() }
                .onFailure { _state.value = _state.value.copy(error = it.message ?: "Fehler") }
        }
    }
}

internal fun List<TransactionDto>.sortedLatestFirst(): List<TransactionDto> =
    sortedWith(
        compareByDescending<TransactionDto> { it.date }
            .thenByDescending { it.createdAt.orEmpty() }
            .thenByDescending { it.id.orEmpty() },
    )
