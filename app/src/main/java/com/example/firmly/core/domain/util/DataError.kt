package com.example.firmly.core.domain.util

sealed interface DataError: Error {
    enum class Network: DataError {
        REQUEST_TIMEOUT,
        TOO_MANY_REQUESTS,
        NO_INTERNET,
        SERVER_ERROR,
        SERIALIZATION,
        UNKNOWN,
        SERVICE_UNAVAILABLE,
        /** CEIDG has nothing for the query: it answers 204 No Content. */
        NOT_FOUND
    }

    enum class Local: DataError {
        DISK_FULL
    }
}
