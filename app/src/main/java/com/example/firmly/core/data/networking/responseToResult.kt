package com.example.firmly.core.data.networking

import com.example.firmly.core.domain.util.DataError
import com.example.firmly.core.domain.util.Result
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.call.body
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType

suspend inline fun <reified T> responseToResult(
    response: HttpResponse
): Result<T, DataError.Network> {
    val contentType = response.contentType()?.contentType

    if (contentType == ContentType.Text.Html.contentType) {
        return Result.Error(DataError.Network.SERVICE_UNAVAILABLE)
    }

    return when(response.status.value) {
        // CEIDG, and our backend after it, answers 204 with an empty body when nothing matches.
        204 -> Result.Error(DataError.Network.NOT_FOUND)
        in 200..299 -> {
            try {
                Result.Success(response.body<T>())
            } catch(e: NoTransformationFoundException) {
                Result.Error(DataError.Network.SERIALIZATION)
            }
        }
        408 -> Result.Error(DataError.Network.REQUEST_TIMEOUT)
        429 -> Result.Error(DataError.Network.TOO_MANY_REQUESTS)
        // Our backend answers 503 when CEIDG is down and it has nothing cached.
        503 -> Result.Error(DataError.Network.SERVICE_UNAVAILABLE)
        in 500..599 -> Result.Error(DataError.Network.SERVER_ERROR)
        else -> Result.Error(DataError.Network.UNKNOWN)
    }
}
