package de.poljansek.budgetbook.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class AnnualSummaryDto(
    val asOf: String,
    val firstYear: Int,
    val currency: String,
    val years: List<AnnualTotalsDto>,
    val forecast: ExpenseForecastDto? = null,
) {
    val currentYear: Int get() = asOf.substringBefore('-').toInt()
}

@Serializable
data class AnnualTotalsDto(
    val year: Int,
    val expenses: Long,
    val incomes: Long,
    val savings: Long,
    val categories: List<AnnualCategoryTotalDto>,
)

@Serializable
data class AnnualCategoryTotalDto(val id: String, val name: String, val amount: Long)

@Serializable
data class ExpenseForecastDto(val completedMonths: Int, val amount: Long)
