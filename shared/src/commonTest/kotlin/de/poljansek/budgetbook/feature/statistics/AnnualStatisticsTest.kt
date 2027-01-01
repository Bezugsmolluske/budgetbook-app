package de.poljansek.budgetbook.feature.statistics

import de.poljansek.budgetbook.core.network.dto.AnnualCategoryTotalDto
import de.poljansek.budgetbook.core.network.dto.AnnualSummaryDto
import de.poljansek.budgetbook.core.network.dto.AnnualTotalsDto
import kotlin.test.Test
import kotlin.test.assertEquals

class AnnualStatisticsTest {

    @Test
    fun changesUseCategoryIdsAndExplainTheTotalDifference() {
        val summary = AnnualSummaryDto(
            asOf = "2027-01-01",
            firstYear = 2025,
            currency = "EUR",
            years = listOf(
                year(2025, "Tanken" to 160000, "Urlaub" to 220000, "Einkaufen" to 510000),
                year(2026, "Reisen" to 400000, "Einkaufen" to 600000),
            ),
        )

        val ranked = summary.categoryChanges(YearComparison(2025, 2026))

        assertEquals(listOf("Reisen", "Einkaufen", "Tanken"), ranked.map { it.name })
        assertEquals(listOf(180000L, 90000L, -160000L), ranked.map { it.difference })
        assertEquals(summary.years[1].expenses - summary.years[0].expenses, ranked.sumOf { it.difference })
    }

    private fun year(year: Int, vararg entries: Pair<String, Long>): AnnualTotalsDto {
        val categories = entries.map { (name, amount) ->
            val id = if (name == "Urlaub" || name == "Reisen") "travel" else name
            AnnualCategoryTotalDto(id, name, amount)
        }
        return AnnualTotalsDto(year, categories.sumOf { it.amount }, 0L, 0L, categories)
    }
}
