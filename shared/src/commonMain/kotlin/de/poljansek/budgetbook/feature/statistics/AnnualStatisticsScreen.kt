package de.poljansek.budgetbook.feature.statistics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.poljansek.budgetbook.core.money.formatMoney
import de.poljansek.budgetbook.core.network.dto.AnnualSummaryDto
import de.poljansek.budgetbook.core.ui.ErrorState
import de.poljansek.budgetbook.core.ui.LoadingState
import de.poljansek.budgetbook.core.ui.RefreshOnEnter
import de.poljansek.budgetbook.core.ui.SimpleDropdown
import de.poljansek.budgetbook.core.ui.formatIsoDate
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun AnnualStatisticsScreen(viewModel: AnnualStatisticsViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RefreshOnEnter(viewModel::refresh)

    val summary = state.summary
    val comparison = state.comparison
    val error = state.error
    when {
        state.loading && summary == null -> LoadingState(Modifier.fillMaxWidth().padding(24.dp))
        error != null -> ErrorState(error, onRetry = viewModel::refresh)
        summary != null && comparison != null -> Column(Modifier.fillMaxSize()) {
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            AnnualStatisticsContent(summary, comparison, state.chartYears(summary.currentYear), viewModel)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnnualStatisticsContent(
    summary: AnnualSummaryDto,
    comparison: YearComparison,
    chartYears: IntRange,
    viewModel: AnnualStatisticsViewModel,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val showDiagrams = selectedTab == 0
    var showForecast by rememberSaveable { mutableStateOf(false) }
    val chartTotals = summary.years.filter { it.year in chartYears }
    val chartLoaded = chartTotals.size == chartYears.count()
    val comparisonYears = (summary.currentYear downTo summary.firstYear).toList()
    val comparisonLoaded = summary.years.any { it.year == comparison.base } &&
        summary.years.any { it.year == comparison.target }
    val comparisonTotals = summary.years.filter {
        it.year in chartYears || it.year == comparison.base || it.year == comparison.target
    }
    val changes = remember(summary, comparison, chartYears) {
        if (comparisonLoaded) summary.copy(years = comparisonTotals).categoryChanges(comparison) else emptyList()
    }
    var selectedCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    val category = changes.find { it.id == selectedCategoryId }
    val currentYear = summary.currentYear
    val yearLabel: (Int) -> String = { year -> if (year == currentYear) "$year*" else year.toString() }

    Column(Modifier.fillMaxSize()) {
        SecondaryTabRow(selectedTabIndex = selectedTab) {
            Tab(selected = showDiagrams, onClick = { selectedTab = 0 }, text = { Text("Diagramme") })
            Tab(selected = !showDiagrams, onClick = { selectedTab = 1 }, text = { Text("Ausgabenänderungen") })
        }
        key(selectedTab) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (showDiagrams) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SimpleDropdown(
                                label = "Startjahr",
                                options = comparisonYears,
                                selected = chartYears.first,
                                onSelected = viewModel::selectStartYear,
                                modifier = Modifier.width(180.dp),
                            )
                            Text(
                                "* Laufendes Jahr bis ${formatIsoDate(summary.asOf)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (chartLoaded) {
                        val years = chartTotals.map { it.year }
                        item(key = "forecast") {
                            ForecastCard(summary, showForecast, onToggle = { showForecast = !showForecast })
                        }
                        item(key = "expenses") {
                            TrendCard("Ausgaben ohne Sparen", summary, years, chartTotals.map { it.expenses }, yearLabel)
                        }
                        item(key = "incomes") {
                            TrendCard("Einnahmen", summary, years, chartTotals.map { it.incomes }, yearLabel)
                        }
                        item(key = "savings") {
                            TrendCard("Sparen", summary, years, chartTotals.map { it.savings }, yearLabel)
                        }
                    }
                } else {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SimpleDropdown(
                                    label = "Basisjahr",
                                    options = comparisonYears.filterNot { it == comparison.target },
                                    selected = comparison.base,
                                    onSelected = viewModel::selectBase,
                                    modifier = Modifier.weight(1f),
                                    display = yearLabel,
                                )
                                SimpleDropdown(
                                    label = "Vergleichsjahr",
                                    options = comparisonYears.filterNot { it == comparison.base },
                                    selected = comparison.target,
                                    onSelected = viewModel::selectTarget,
                                    modifier = Modifier.weight(1f),
                                    display = yearLabel,
                                )
                            }
                            if (comparisonLoaded) {
                                val change = changes.sumOf { it.difference }
                                Text(
                                    "${signedMoney(change, summary.currency)} gesamt",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                if (changes.isEmpty()) Text("Keine Ausgaben in den ausgewählten Jahren.")
                            }
                        }
                    }
                    items(changes, key = { it.id }) { change ->
                        Column {
                            CategoryChangeRow(change, summary.currency) { selectedCategoryId = change.id }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    if (!showDiagrams && chartLoaded && category != null) {
        AlertDialog(
            onDismissRequest = { selectedCategoryId = null },
            title = { Text(category.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnnualChart(
                        years = chartTotals.map { it.year },
                        amounts = chartTotals.map { year -> year.categories.find { it.id == category.id }?.amount ?: 0L },
                        currency = summary.currency,
                        currentYear = currentYear,
                        yearLabel = yearLabel,
                        bars = true,
                    )
                    Text("* Laufendes Jahr bis ${formatIsoDate(summary.asOf)}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { selectedCategoryId = null }) { Text("Schließen") } },
        )
    }
}

@Composable
private fun CategoryChangeRow(change: CategoryChange, currency: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClickLabel = "Jahresbalken öffnen", role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(change.name, style = MaterialTheme.typography.titleSmall)
            Text(
                "${formatMoney(change.base, currency)} auf ${formatMoney(change.target, currency)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val color = when {
            change.difference > 0L -> MaterialTheme.colorScheme.error
            change.difference < 0L -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        Text(signedMoney(change.difference, currency), color = color, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun ForecastCard(summary: AnnualSummaryDto, showForecast: Boolean, onToggle: () -> Unit) {
    val current = summary.years.find { it.year == summary.currentYear } ?: return
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Ausgaben ${current.year}", style = MaterialTheme.typography.titleMedium)
            Text("${formatMoney(current.expenses, summary.currency)} gebucht bis ${formatIsoDate(summary.asOf)}")
            val forecast = summary.forecast
            if (forecast != null) {
                FilterChip(
                    selected = showForecast,
                    onClick = onToggle,
                    label = { Text("Hochrechnung anzeigen") },
                )
                if (showForecast) {
                    Text("Geschätzt ${formatMoney(forecast.amount, summary.currency)} im Gesamtjahr")
                    Text(
                        "Hochgerechnet aus ${forecast.completedMonths} abgeschlossenen Monaten.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                Text("Hochrechnung ab drei abgeschlossenen Monaten.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun TrendCard(
    title: String,
    summary: AnnualSummaryDto,
    years: List<Int>,
    amounts: List<Long>,
    yearLabel: (Int) -> String,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            AnnualChart(years, amounts, summary.currency, summary.currentYear, yearLabel)
        }
    }
}

private fun signedMoney(amount: Long, currency: String): String =
    if (amount > 0) "+${formatMoney(amount, currency)}" else formatMoney(amount, currency)
