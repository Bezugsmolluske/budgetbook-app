package de.poljansek.budgetbook.feature.statistics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AnnualChartTest {
    @Test
    fun eachSeriesGetsItsOwnRoundScale() {
        val income = annualChartScale(listOf(8_000_000L, 8_100_000L))
        val savings = annualChartScale(listOf(500_000L, 800_000L))

        assertEquals(listOf(0L, 2_500_000L, 5_000_000L, 7_500_000L, 10_000_000L), income.ticks)
        assertEquals(listOf(0L, 200_000L, 400_000L, 600_000L, 800_000L), savings.ticks)
        assertTrue(savings.position(800_000L) < income.position(800_000L))
    }

    @Test
    fun zeroAndNegativeValuesKeepAVisibleBaseline() {
        val empty = annualChartScale(listOf(0L, 0L))
        assertEquals(1f, empty.position(0L))
        assertTrue(empty.ticks.last() > 0)

        val negative = annualChartScale(listOf(-75_000L, -50_000L))
        assertEquals(0f, negative.position(0L))
        assertTrue(negative.position(-75_000L) in 0f..1f)

        val mixed = annualChartScale(listOf(-50_000L, 50_000L))
        assertEquals(0.5f, mixed.position(0L))
        assertTrue(0L in mixed.ticks)
    }
}
