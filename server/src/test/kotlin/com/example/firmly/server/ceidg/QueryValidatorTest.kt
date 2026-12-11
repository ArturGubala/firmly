package com.example.firmly.server.ceidg

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class QueryValidatorTest {

    private fun search(vararg params: Pair<String, List<String>>) =
        QueryValidator.validate(Endpoint.SEARCH, mapOf(*params))

    @Test
    fun `valid search is accepted, trimmed and sorted`() {
        val result = search(
            "status" to listOf("AKTYWNY"),
            "nip" to listOf(" 1234567890 "),
            "nazwisko" to listOf("Kowalska-Nowak"),
            "page" to listOf("2"),
        )

        val query = assertIs<QueryValidation.Valid>(result).query
        assertEquals(
            listOf("nazwisko" to "Kowalska-Nowak", "nip" to "1234567890", "page" to "2", "status" to "AKTYWNY"),
            query.params,
        )
    }

    @Test
    fun `parameter order does not change the cache key`() {
        val a = assertIs<QueryValidation.Valid>(search("nip" to listOf("1234567890"), "page" to listOf("1"))).query
        val b = assertIs<QueryValidation.Valid>(search("page" to listOf("1"), "nip" to listOf("1234567890"))).query
        assertEquals(a.cacheKey, b.cacheKey)
        assertEquals(a.logId, b.logId)
    }

    @Test
    fun `page 0 is accepted, as CEIDG numbers pages from 0`() {
        val query = assertIs<QueryValidation.Valid>(search("nip" to listOf("1234567890"), "page" to listOf("0"))).query
        assertEquals(listOf("nip" to "1234567890", "page" to "0"), query.params)
    }

    @Test
    fun `unknown parameter is rejected`() {
        val result = search("nip" to listOf("1234567890"), "foo" to listOf("1"))
        assertEquals("unknown parameter 'foo'", assertIs<QueryValidation.Invalid>(result).reason)
    }

    @Test
    fun `malformed values are rejected without echoing them`() {
        val bad = listOf(
            "nip" to "123",
            "regon" to "12345678",
            "kod" to "00000",
            "page" to "-1",
            "limit" to "500",
            "nazwa" to "a".repeat(201),
            "imie" to "Jan\u0000",
            "status" to "aktywny",
            "dataod" to "01.01.2020",
        )
        for ((name, value) in bad) {
            val result = search(name to listOf(value))
            val reason = assertIs<QueryValidation.Invalid>(result, "$name=$value should be rejected").reason
            assertTrue(!reason.contains(value), "reason must not echo the value")
        }
    }

    @Test
    fun `too many values for one parameter are rejected`() {
        val result = search("status" to List(11) { "AKTYWNY" })
        assertIs<QueryValidation.Invalid>(result)
    }

    @Test
    fun `detail needs a GUID in ids`() {
        assertIs<QueryValidation.Invalid>(QueryValidator.validate(Endpoint.DETAIL, emptyMap()))
        assertIs<QueryValidation.Invalid>(QueryValidator.validate(Endpoint.DETAIL, mapOf("ids" to listOf("123"))))
        assertIs<QueryValidation.Invalid>(
            QueryValidator.validate(Endpoint.DETAIL, mapOf("nip" to listOf("1234567890")))
        )
        val valid = QueryValidator.validate(
            Endpoint.DETAIL,
            mapOf("ids" to listOf("31F87519-1C2D-4E5F-A1B2-6D5C0522FA7A")),
        )
        assertIs<QueryValidation.Valid>(valid)
    }
}
