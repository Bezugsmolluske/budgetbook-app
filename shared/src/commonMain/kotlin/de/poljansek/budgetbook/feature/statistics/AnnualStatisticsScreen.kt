package de.poljansek.budgetbook.feature.statistics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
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
            AnnualStatisticsContent(summary, comparison, viewModel)
        }
    }
}

@Composable
private fun AnnualStatisticsContent(
    summary: AnnualSummaryDto,
    comparison: YearComparison,
    viewModel: AnnualStatisticsViewModel,
) {
    val years = summary.years.map { it.year }
    val changes = remember(summary, comparison) { summary.categoryChanges(comparison) }
    var selectedCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    val category = changes.find { it.id == selectedCategoryId }
    val currentYear = summary.currentYear
    val yearLabel: (Int) -> String = { year -> if (year == currentYear) "$year*" else year.toString() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                YearSelection(summary, viewModel::addYear, viewModel::removeYear)
                Text(
                    "* $currentYear bis ${formatIsoDate(summary.asOf)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Ausgabenänderungen", style = MaterialTheme.typography.titleLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SimpleDropdown(
                        label = "Basisjahr",
                        options = years.asReversed().filterNot { it == comparison.target },
                        selected = comparison.base,
                        onSelected = viewModel::selectBase,
                        modifier = Modifier.weight(1f),
                        display = yearLabel,
                    )
                    SimpleDropdown(
                        label = "Vergleichsjahr",
                        options = years.asReversed().filterNot { it == comparison.base },
                        selected = comparison.target,
                        onSelected = viewModel::selectTarget,
                        modifier = Modifier.weight(1f),
                        display = yearLabel,
                    )
                }
                val change = changes.sumOf { it.difference }
                Text(
                    "Ausgaben ohne Sparen · ${signedMoney(change, summary.currency)} gesamt",
                    style = MaterialTheme.typography.titleSmall,
                )
                if (changes.isEmpty()) Text("Keine Ausgaben in den ausgewählten Jahren.")
            }
        }
        items(changes, key = { it.id }) { change ->
            Column {
                CategoryChangeRow(change, summary.currency) { selectedCategoryId = change.id }
                HorizontalDivider()
            }
        }
        item(key = "forecast") { ForecastCard(summary) }
        item(key = "incomes") {
            TrendCard("Einnahmen", summary, summary.years.map { it.incomes }, yearLabel)
        }
        item(key = "savings") {
            Column(Modifier.padding(bottom = 16.dp)) {
                TrendCard("Sparen", summary, summary.years.map { it.savings }, yearLabel)
            }
        }
    }

    if (category != null) {
        AlertDialog(
            onDismissRequest = { selectedCategoryId = null },
            title = { Text(category.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnnualChart(
                        years = years,
                        amounts = summary.years.map { year -> year.categories.find { it.id == category.id }?.amount ?: 0L },
                        currency = summary.currency,
                        currentYear = currentYear,
                        yearLabel = yearLabel,
                        bars = true,
                    )
                    Text("* $currentYear bis ${formatIsoDate(summary.asOf)}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { selectedCategoryId = null }) { Text("Schließen") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YearSelection(summary: AnnualSummaryDto, addYear: (Int) -> Unit, removeYear: (Int) -> Unit) {
    val years = summary.years.map { it.year }
    val available = (summary.currentYear downTo summary.firstYear).filterNot(years::contains)
    val additional = years.filter { it < summary.currentYear - 2 }
    Text("Diagrammjahre · ${years.joinToString(", ")}", style = MaterialTheme.typography.titleSmall)
    if (additional.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            additional.forEach { year ->
                InputChip(
                    selected = true,
                    onClick = { removeYear(year) },
                    label = { Text("$year entfernen") },
                )
            }
        }
    }
    if (available.isNotEmpty()) {
        SimpleDropdown<Int?>(
            label = "Jahr hinzufügen",
            options = available,
            selected = null,
            onSelected = { if (it != null) addYear(it) },
            modifier = Modifier.fillMaxWidth(),
            display = { it?.toString().orEmpty() },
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
private fun ForecastCard(summary: AnnualSummaryDto) {
    var showForecast by rememberSaveable { mutableStateOf(false) }
    val current = summary.years.find { it.year == summary.currentYear } ?: return
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Ausgaben ${current.year}", style = MaterialTheme.typography.titleMedium)
            Text("${formatMoney(current.expenses, summary.currency)} gebucht bis ${formatIsoDate(summary.asOf)}")
            val forecast = summary.forecast
            if (forecast != null) {
                FilterChip(
                    selected = showForecast,
                    onClick = { showForecast = !showForecast },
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
private fun TrendCard(title: String, summary: AnnualSummaryDto, amounts: List<Long>, yearLabel: (Int) -> String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            AnnualChart(summary.years.map { it.year }, amounts, summary.currency, summary.currentYear, yearLabel)
        }
    }
}

@Composable
private fun AnnualChart(
    years: List<Int>,
    amounts: List<Long>,
    currency: String,
    currentYear: Int,
    yearLabel: (Int) -> String,
    bars: Boolean = false,
) {
    if (years.isEmpty()) return
    val color = MaterialTheme.colorScheme.primary
    val partialColor = MaterialTheme.colorScheme.tertiary
    val axisColor = MaterialTheme.colorScheme.outlineVariant
    val min = minOf(0L, amounts.minOrNull() ?: 0L).toDouble()
    val max = maxOf(1L, amounts.maxOrNull() ?: 0L).toDouble()

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val viewportWidth = maxWidth
        val chartWidth = maxOf(viewportWidth, 74.dp * years.size)
        val scrollState = rememberScrollState()
        Column {
            Column(Modifier.horizontalScroll(scrollState).width(chartWidth)) {
                Canvas(Modifier.fillMaxWidth().height(104.dp)) {
                    val slot = size.width / years.size
                    fun x(index: Int) = (index + 0.5f) * slot
                    fun y(amount: Long) = (size.height - 4.dp.toPx()) -
                        ((amount - min) / (max - min)).toFloat() * (size.height - 8.dp.toPx())
                    val zero = y(0L)
                    drawLine(axisColor, Offset(0f, zero), Offset(size.width, zero), strokeWidth = 1.dp.toPx())
                    amounts.forEachIndexed { index, amount ->
                        val partial = years[index] == currentYear
                        val pointColor = if (partial) partialColor else color
                        val position = Offset(x(index), y(amount))
                        if (bars) {
                            val width = minOf(slot * 0.62f, 64.dp.toPx())
                            drawRect(
                                color = pointColor,
                                topLeft = Offset(position.x - width / 2f, minOf(zero, position.y)),
                                size = Size(width, kotlin.math.abs(zero - position.y)),
                            )
                        } else {
                            if (index > 0) {
                                drawLine(
                                    color = pointColor,
                                    start = Offset(x(index - 1), y(amounts[index - 1])),
                                    end = position,
                                    strokeWidth = 2.dp.toPx(),
                                    pathEffect = if (partial) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())) else null,
                                )
                            }
                            drawCircle(pointColor, radius = 3.dp.toPx(), center = position)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    years.forEachIndexed { index, year ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(yearLabel(year), style = MaterialTheme.typography.labelLarge)
                            Text(
                                formatMoney(amounts[index], currency),
                                modifier = Modifier.padding(horizontal = 2.dp),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            if (chartWidth > viewportWidth) {
                HorizontalScrollbar(
                    adapter = rememberScrollbarAdapter(scrollState),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
            }
        }
    }
}

private fun signedMoney(amount: Long, currency: String): String =
    if (amount > 0) "+${formatMoney(amount, currency)}" else formatMoney(amount, currency)
