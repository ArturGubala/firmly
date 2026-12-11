package com.example.firmly.server.security

import io.ktor.http.auth.HttpAuthHeader
import io.ktor.server.auth.AuthenticationConfig
import io.ktor.server.auth.bearer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val APP_CHECK_HEADER = "X-Firebase-AppCheck"
const val APP_CHECK_AUTH = "app-check"

/** Set on calls that came with a valid App Check token. */
data object AppCheckPrincipal

/**
 * Registers the [APP_CHECK_AUTH] provider: routes inside `authenticate(APP_CHECK_AUTH)`
 * answer 401 unless the request carries a valid App Check token.
 */
fun AuthenticationConfig.appCheck(verifier: AppCheckVerifier) {
    bearer(APP_CHECK_AUTH) {
        authHeader { call ->
            call.request.headers[APP_CHECK_HEADER]
                ?.takeIf { it.isNotBlank() }
                ?.let { HttpAuthHeader.Single("Bearer", it) }
        }
        authenticate { credential ->
            // The first check of a key may fetch Firebase's JWKS over the network.
            val valid = withContext(Dispatchers.IO) { verifier.verify(credential.token) }
            if (valid) AppCheckPrincipal else null
        }
    }
}
