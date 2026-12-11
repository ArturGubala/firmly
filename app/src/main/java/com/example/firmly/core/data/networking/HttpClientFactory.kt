package com.example.firmly.core.data.networking

import com.example.firmly.BuildConfig
import com.example.firmly.core.appcheck.APP_CHECK_HEADER
import com.example.firmly.core.appcheck.AppCheckTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.ANDROID
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json

object HttpClientFactory {

    @OptIn(ExperimentalSerializationApi::class)
    fun create(engine: HttpClientEngine, appCheckTokenProvider: AppCheckTokenProvider): HttpClient {
        return HttpClient(engine) {
            install(Logging) {
                // Bodies hold personal data of sole traders: log them only in debug builds.
                level = if (BuildConfig.DEBUG) LogLevel.ALL else LogLevel.NONE
                logger = Logger.ANDROID
                sanitizeHeader { header -> header == APP_CHECK_HEADER }
            }
            install(appCheckPlugin(appCheckTokenProvider))
            install(ContentNegotiation) {
                json(
                    json = Json {
                        ignoreUnknownKeys = true
                        explicitNulls = false
                    }
                )
            }
            defaultRequest {
                contentType(ContentType.Application.Json)
            }
        }
    }
}

/** Adds the App Check token to every request to the backend. */
private fun appCheckPlugin(tokenProvider: AppCheckTokenProvider) = createClientPlugin("AppCheck") {
    onRequest { request, _ ->
        tokenProvider.token()?.let { token -> request.headers.append(APP_CHECK_HEADER, token) }
    }
}
