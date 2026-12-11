package com.example.firmly.server.ceidg

import java.security.MessageDigest

enum class Endpoint(val upstreamPath: String) {
    /** `GET /firmy` – search, returns a list. */
    SEARCH("firmy"),

    /** `GET /firma?ids=` – details of one or more entries. */
    DETAIL("firma"),
}

/**
 * A validated, normalized query to CEIDG. Parameters are sorted, so the same search
 * written in a different order hits the same cache entry.
 */
class CeidgQuery(val endpoint: Endpoint, params: List<Pair<String, String>>) {
    val params: List<Pair<String, String>> = params.sortedWith(compareBy({ it.first }, { it.second }))

    /** Cache key. Holds personal data (names, NIPs), so it stays in memory and is never logged. */
    val cacheKey: String = endpoint.upstreamPath + "?" + this.params.joinToString("&") { (k, v) -> "$k=$v" }

    /** Short hash of [cacheKey], safe to log. */
    val logId: String by lazy {
        MessageDigest.getInstance("SHA-256")
            .digest(cacheKey.toByteArray())
            .take(6)
            .joinToString("") { "%02x".format(it) }
    }

    override fun equals(other: Any?): Boolean = other is CeidgQuery && other.cacheKey == cacheKey
    override fun hashCode(): Int = cacheKey.hashCode()
    override fun toString(): String = "CeidgQuery(${endpoint.name}, $logId)"
}
