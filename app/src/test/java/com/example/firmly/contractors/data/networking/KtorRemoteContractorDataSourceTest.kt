package com.example.firmly.contractors.data.networking

import com.example.firmly.core.data.networking.HttpClientFactory
import com.example.firmly.core.domain.util.DataError
import com.example.firmly.core.domain.util.Result
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class KtorRemoteContractorDataSourceTest {

    @Test
    fun `search with no match (204) is an empty list, not an error`() = runBlocking {
        val result = dataSource(noContent()).getContractorList(mapOf("nip" to "7743306562", "page" to "0"))

        assertEquals(Result.Success(emptyList<Any>()), result)
    }

    @Test
    fun `search returns the companies CEIDG found`() = runBlocking {
        val result = dataSource(json("""{"firmy": [$COMPANY], "count": 1}"""))
            .getContractorList(mapOf("nip" to "7743306562", "page" to "0"))

        val companies = (result as Result.Success).data
        assertEquals(listOf("7743306562"), companies.map { it.taxNumber })
    }

    @Test
    fun `search still reports real errors`() = runBlocking {
        val result = dataSource(json("{}", HttpStatusCode.ServiceUnavailable))
            .getContractorList(mapOf("nazwa" to "piekarnia", "page" to "0"))

        assertEquals(Result.Error(DataError.Network.SERVICE_UNAVAILABLE), result)
    }

    @Test
    fun `details of an unknown company (204) are NOT_FOUND`() = runBlocking {
        val result = dataSource(noContent()).getContractor(ID)

        assertEquals(Result.Error(DataError.Network.NOT_FOUND), result)
    }

    @Test
    fun `details with an empty list are NOT_FOUND`() = runBlocking {
        val result = dataSource(json("""{"firma": []}""")).getContractor(ID)

        assertEquals(Result.Error(DataError.Network.NOT_FOUND), result)
    }

    @Test
    fun `details return the company`() = runBlocking {
        val result = dataSource(json("""{"firma": [$COMPANY]}""")).getContractor(ID)

        assertEquals(listOf(ID), (result as Result.Success).data.map { it.id })
    }

    private fun dataSource(engine: MockEngine) =
        KtorRemoteContractorDataSource(HttpClientFactory.create(engine) { null })

    companion object {
        private const val ID = "B8FC3252-8601-4A97-BE96-59769973E563"

        private val COMPANY = """
            {
              "id": "$ID",
              "nazwa": "Firma Testowa",
              "adresDzialalnosci": {"ulica": "ul. Długa", "budynek": "1", "miasto": "Płock", "kod": "09-400"},
              "wlasciciel": {"imie": "Jan", "nazwisko": "Kowalski", "nip": "7743306562", "regon": "544522237"},
              "dataRozpoczecia": "2020-01-01",
              "status": "AKTYWNY"
            }
        """.trimIndent()

        /** What CEIDG, and our backend after it, answers when nothing matches. */
        fun noContent() = MockEngine { respond("", HttpStatusCode.NoContent) }

        fun json(body: String, status: HttpStatusCode = HttpStatusCode.OK) = MockEngine {
            respond(body, status, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
        }
    }
}
