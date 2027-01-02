package de.poljansek.budgetbook.feature.statistics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.poljansek.budgetbook.core.money.formatMoney
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
internal fun AnnualChart(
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
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val scale = remember(amounts) { annualChartScale(amounts) }
    val plotHeight = if (bars) 160.dp else 192.dp
    val plotPadding = with(LocalDensity.current) { 10.sp.toDp() } + 4.dp

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val maximumAxisWidth = maxWidth * 0.42f
        Row {
            AnnualChartAxis(scale, currency, plotHeight, plotPadding, maximumAxisWidth)
            BoxWithConstraints(Modifier.weight(1f)) {
                val viewportWidth = maxWidth
                val chartWidth = maxOf(viewportWidth, 74.dp * years.size)
                val scrollState = rememberScrollState()
                Column {
                    Column(Modifier.horizontalScroll(scrollState).width(chartWidth)) {
                        Canvas(Modifier.fillMaxWidth().height(plotHeight)) {
                            val slot = size.width / years.size
                            fun x(index: Int) = (index + 0.5f) * slot
                            val inset = plotPadding.toPx()
                            fun y(amount: Long) = inset +
                                scale.position(amount) * (size.height - 2 * inset).coerceAtLeast(0f)
                            val zero = y(0L)
                            scale.ticks.forEach { tick ->
                                val y = y(tick)
                                drawLine(
                                    color = if (tick == 0L) axisColor else gridColor,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = 1.dp.toPx(),
                                )
                            }
                            amounts.forEachIndexed { index, amount ->
                                val partial = years[index] == currentYear
                                val pointColor = if (partial) partialColor else color
                                val position = Offset(x(index), y(amount))
                                if (bars) {
                                    val width = minOf(slot * 0.62f, 64.dp.toPx())
                                    drawRect(
                                        color = pointColor,
                                        topLeft = Offset(position.x - width / 2f, minOf(zero, position.y)),
                                        size = Size(width, abs(zero - position.y)),
                                    )
                                } else {
                                    if (index > 0) {
                                        drawLine(
                                            color = pointColor,
                                            start = Offset(x(index - 1), y(amounts[index - 1])),
                                            end = position,
                                            strokeWidth = 2.dp.toPx(),
                                            pathEffect = if (partial) {
                                                PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                                            } else {
                                                null
                                            },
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
    }
}

@Composable
private fun AnnualChartAxis(
    scale: AnnualChartScale,
    currency: String,
    height: Dp,
    plotPadding: Dp,
    maxWidth: Dp,
) {
    Layout(
        modifier = Modifier.widthIn(max = maxWidth).height(height).padding(end = 8.dp),
        content = {
            scale.ticks.forEach { value ->
                val label = formatMoney(value, currency)
                Text(
                    text = if (value % 100 == 0L) label.replace(",00 ", " ") else label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
    ) { measurables, constraints ->
        val labels = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
        val width = labels.maxOf { it.width }
        val inset = plotPadding.toPx()
        val plotHeight = (constraints.maxHeight - 2 * inset).coerceAtLeast(0f)
        layout(width, constraints.maxHeight) {
            labels.forEachIndexed { index, label ->
                val center = inset + scale.position(scale.ticks[index]) * plotHeight
                label.placeRelative(width - label.width, (center - label.height / 2f).roundToInt())
            }
        }
    }
}

internal data class AnnualChartScale(val ticks: List<Long>) {
    fun position(amount: Long): Float =
        ((ticks.last().toDouble() - amount) / (ticks.last().toDouble() - ticks.first())).toFloat()
}

internal fun annualChartScale(amounts: List<Long>): AnnualChartScale {
    val lower = minOf(0L, amounts.minOrNull() ?: 0L)
    val upper = maxOf(0L, amounts.maxOrNull() ?: 0L)
    if (lower == upper) return AnnualChartScale(listOf(0L, 2500L, 5000L, 7500L, 10000L))

    val roughStep = ((upper.toDouble() - lower) / 4).coerceAtLeast(1.0)
    val magnitude = 10.0.pow(floor(log10(roughStep)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).first { it * magnitude >= roughStep }
        .times(magnitude).roundToLong().toDouble()
    val first = floor(lower / step).toInt()
    val last = ceil(upper / step).toInt()
    val ticks = (first..last).map { (it * step).roundToLong() }
    return AnnualChartScale(ticks)
}
