package de.poljansek.budgetbook.core.network

import de.poljansek.budgetbook.core.network.dto.BookType
import de.poljansek.budgetbook.core.network.dto.TransactionWriteDto
import de.poljansek.budgetbook.feature.statistics.AnnualStatisticsViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class KtorBudgetBookApiTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun getSummaryParsesBuckets() = runTest {
        val engine = MockEngine {
            respond(
                content = """
                    {
                      "from": "2026-01-01",
                      "to": "2026-03-31",
                      "currency": "EUR",
                      "expensesTotal": 100,
                      "incomesTotal": 200,
                      "net": 100,
                      "mean": 33,
                      "buckets": [
                        {"period": "2026-01", "expenses": 100, "incomes": 200, "net": 100}
                      ]
                    }
                """.trimIndent(),
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val summary = api(engine).getSummary(from = "2026-01-01", to = "2026-03-31")
        assertEquals(100, summary.net)
        assertEquals("2026-01", summary.buckets.single().period)
    }

    @Test
    fun annualSummaryRequestsSelectedYearsAndParsesForecast() = runTest {
        val engine = MockEngine { request ->
            assertEquals("/transactions/summary/annual", request.url.encodedPath)
            assertEquals("2023,2025,2026,2027", request.url.parameters["years"])
            respond(
                content = """{
                    "asOf":"2027-04-04","firstYear":2023,"currency":"EUR",
                    "years":[{"year":2027,"expenses":1200,"incomes":3400,"savings":500,"categories":[]}],
                    "forecast":{"completedMonths":3,"amount":4000}
                }""",
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result = api(engine).getAnnualSummary(setOf(2027, 2023, 2025, 2026))
        assertEquals(2027, result.currentYear)
        assertEquals(4000L, result.forecast?.amount)
        assertEquals(500L, result.years.single().savings)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun comparingOlderYearsKeepsTheDiagramYearsIndependent() = runTest {
        val requests = mutableListOf<String?>()
        val engine = MockEngine { request ->
            val selected = request.url.parameters["years"]
            requests += selected
            val years = (selected ?: "2025,2026,2027").split(",")
            val totals = years.joinToString(",") { year ->
                """{"year":$year,"expenses":0,"incomes":0,"savings":0,"categories":[]}"""
            }
            respond(
                content = """{"asOf":"2027-01-01","firstYear":2019,"currency":"EUR","years":[$totals]}""",
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val model = AnnualStatisticsViewModel(api(engine))
            model.refresh()
            runCurrent()
            model.state.first { !it.loading }
            model.selectBase(2019)
            runCurrent()
            model.state.first { !it.loading }
            model.selectTarget(2021)
            runCurrent()
            model.state.first { !it.loading }

            assertEquals(listOf(null, "2019,2025,2026,2027", "2019,2021,2025,2026,2027"), requests)
            assertEquals(2019, model.state.value.comparison?.base)
            assertEquals(2021, model.state.value.comparison?.target)
            assertEquals(2025..2027, model.state.value.chartYears(2027))

            model.selectStartYear(2022)
            runCurrent()
            model.state.first { !it.loading }
            assertEquals("2019,2021,2022,2023,2024,2025,2026,2027", requests.last())
            assertEquals(2022..2027, model.state.value.chartYears(2027))

            model.selectStartYear(2026)
            assertEquals(2019, model.state.value.comparison?.base)
            assertEquals(2021, model.state.value.comparison?.target)
            assertEquals(2026..2027, model.state.value.chartYears(2027))
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun createTransactionSendsCents() = runTest {
        val engine = MockEngine {
            respond(
                content = """
                    {
                      "id": "abc",
                      "version": 0,
                      "date": "2026-03-15",
                      "description": "Einkauf",
                      "amount": 4250,
                      "currency": "EUR",
                      "type": "EXPENSE",
                      "category": {"id": "cat-1", "name": "Lebensmittel", "type": "EXPENSE"}
                    }
                """.trimIndent(),
                status = HttpStatusCode.Created,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val created = api(engine).createTransaction(
            TransactionWriteDto(
                date = "2026-03-15",
                description = "Einkauf",
                amount = 4250,
                type = BookType.EXPENSE,
                categoryId = "cat-1",
            )
        )
        assertEquals("abc", created.id)
        assertEquals(4250, created.amount)
        assertEquals("Lebensmittel", created.category.name)
    }

    @Test
    fun updateTransactionMapsConflict() = runTest {
        val engine = MockEngine {
            respond(
                """{"code":"CONFLICT","message":"version mismatch"}""",
                status = HttpStatusCode.Conflict,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        assertFailsWith<ConflictException> {
            api(engine).updateTransaction(
                "abc",
                TransactionWriteDto(
                    id = "abc",
                    version = 0,
                    date = "2026-03-15",
                    description = "Einkauf",
                    amount = 4250,
                    type = BookType.EXPENSE,
                    categoryId = "cat-1",
                )
            )
        }
    }

    @Test
    fun restoreJsonUploadsBackupBytes() = runTest {
        val payload = """{"schemaVersion":3,"categories":[{"name":"Auto"}],"transactions":[]}""".encodeToByteArray()
        var uploadedBytes = 0L
        val engine = MockEngine { request ->
            uploadedBytes = request.body.contentLength ?: 0
            respond(
                """{"filename":"backup.json","categories":1,"transactions":0}""",
                status = HttpStatusCode.Created,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val restored = api(engine).restoreJsonBackup(payload, "backup.json")
        assertEquals("backup.json", restored.filename)
        assertEquals(1, restored.categories)
        assertTrue(uploadedBytes >= payload.size)
    }

    private fun api(engine: MockEngine): KtorBudgetBookApi {
        val client = HttpClient(engine) {
            expectSuccess = false
            install(ContentNegotiation) { json(json) }
        }
        return KtorBudgetBookApi(client) { "http://localhost:8080" }
    }
}
