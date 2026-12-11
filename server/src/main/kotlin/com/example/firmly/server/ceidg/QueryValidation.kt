package com.example.firmly.server.ceidg

sealed interface QueryValidation {
    data class Valid(val query: CeidgQuery) : QueryValidation

    /** [reason] names the parameter, never its value. */
    data class Invalid(val reason: String) : QueryValidation
}

/**
 * Only parameters on the allow list reach CEIDG, and each value must look like what CEIDG expects.
 * This keeps the proxy from being used as a general-purpose gateway to the API with our token.
 */
object QueryValidator {

    private const val MAX_VALUES_PER_PARAMETER = 10

    private val NIP = Regex("""^\d{10}$""")
    private val REGON = Regex("""^(\d{9}|\d{14})$""")
    private val POSTAL_CODE = Regex("""^\d{2}-\d{3}$""")
    private val DATE = Regex("""^\d{4}-\d{2}-\d{2}$""")
    private val PKD = Regex("""^[0-9A-Za-z.]{1,10}$""")
    private val STATUS = Regex("""^[A-Z_]{1,60}$""")
    private val GUID = Regex("""^[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}$""")

    private fun pattern(regex: Regex): (String) -> Boolean = { regex.matches(it) }

    private fun text(maxLength: Int): (String) -> Boolean = { value ->
        value.length in 1..maxLength && value.none { it.isISOControl() }
    }

    private fun number(range: IntRange): (String) -> Boolean = { value ->
        value.length <= 6 && value.toIntOrNull()?.let { it in range } == true
    }

    private val searchRules: Map<String, (String) -> Boolean> = mapOf(
        "nip" to pattern(NIP),
        "nip_sc" to pattern(NIP),
        "regon" to pattern(REGON),
        "regon_sc" to pattern(REGON),
        "nazwa" to text(200),
        "imie" to text(100),
        "nazwisko" to text(100),
        "ulica" to text(100),
        "budynek" to text(20),
        "lokal" to text(20),
        "miasto" to text(100),
        "gmina" to text(100),
        "powiat" to text(100),
        "wojewodztwo" to text(100),
        "kod" to pattern(POSTAL_CODE),
        "pkd" to pattern(PKD),
        "dataod" to pattern(DATE),
        "datado" to pattern(DATE),
        "status" to pattern(STATUS),
        // CEIDG numbers pages from 0: page=1 is the second page.
        "page" to number(0..10_000),
        "limit" to number(1..50),
    )

    private val detailRules: Map<String, (String) -> Boolean> = mapOf(
        "ids" to pattern(GUID),
    )

    fun validate(endpoint: Endpoint, parameters: Map<String, List<String>>): QueryValidation {
        val rules = when (endpoint) {
            Endpoint.SEARCH -> searchRules
            Endpoint.DETAIL -> detailRules
        }

        if (endpoint == Endpoint.DETAIL && parameters["ids"].isNullOrEmpty()) {
            return QueryValidation.Invalid("missing parameter 'ids'")
        }

        val params = mutableListOf<Pair<String, String>>()
        for ((name, values) in parameters) {
            val rule = rules[name] ?: return QueryValidation.Invalid("unknown parameter '${name.safeForLog()}'")
            if (values.size > MAX_VALUES_PER_PARAMETER) {
                return QueryValidation.Invalid("too many values for '$name'")
            }
            for (raw in values) {
                val value = raw.trim()
                if (!rule(value)) return QueryValidation.Invalid("invalid value for '$name'")
                params += name to value
            }
        }
        return QueryValidation.Valid(CeidgQuery(endpoint, params))
    }
}

/** Parameter names come from the client: keep them short and free of characters that could forge log lines. */
private fun String.safeForLog(): String = filter { it.isLetterOrDigit() || it == '_' }.take(40)
