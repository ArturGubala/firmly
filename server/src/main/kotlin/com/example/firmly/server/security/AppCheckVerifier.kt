package com.example.firmly.server.security

import com.auth0.jwk.JwkException
import com.auth0.jwk.JwkProvider
import com.auth0.jwk.JwkProviderBuilder
import com.auth0.jwt.JWT
import com.auth0.jwt.JWTVerifier
import com.auth0.jwt.algorithms.Algorithm
import com.auth0.jwt.exceptions.JWTVerificationException
import com.auth0.jwt.interfaces.RSAKeyProvider
import org.slf4j.LoggerFactory
import java.net.URI
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.util.concurrent.TimeUnit

/**
 * Checks Firebase App Check tokens (the `X-Firebase-AppCheck` header), as described in
 * "Verify App Check tokens using a JWT library" in the Firebase docs:
 * RS256 signature by a key from Firebase's JWKS, `typ` = JWT, issuer and audience of our
 * Firebase project, not expired, and optionally one of our app IDs as the subject.
 */
class AppCheckVerifier(
    projectNumber: String,
    private val allowedAppIds: Set<String>,
    keyProvider: RSAKeyProvider,
) {
    private val log = LoggerFactory.getLogger(AppCheckVerifier::class.java)

    private val verifier: JWTVerifier = JWT.require(Algorithm.RSA256(keyProvider))
        .withIssuer("https://firebaseappcheck.googleapis.com/$projectNumber")
        .withAudience("projects/$projectNumber")
        .withClaimPresence("exp")
        .withClaimPresence("sub")
        .build()

    fun verify(token: String): Boolean = try {
        val jwt = verifier.verify(token)
        when {
            jwt.type != "JWT" -> reject("unexpected typ")
            allowedAppIds.isNotEmpty() && jwt.subject !in allowedAppIds -> reject("app ID not allowed")
            else -> true
        }
    } catch (e: JWTVerificationException) {
        reject(e::class.simpleName ?: "invalid token")
    }

    private fun reject(reason: String): Boolean {
        log.debug("App Check token rejected: {}", reason)
        return false
    }
}

/** Public keys Firebase signs App Check tokens with. Cached for 6 hours, as Firebase recommends. */
class FirebaseAppCheckKeys(
    jwksUrl: String = "https://firebaseappcheck.googleapis.com/v1/jwks",
) : RSAKeyProvider {

    private val log = LoggerFactory.getLogger(FirebaseAppCheckKeys::class.java)

    private val provider: JwkProvider = JwkProviderBuilder(URI(jwksUrl).toURL())
        .cached(10, 6, TimeUnit.HOURS)
        .rateLimited(10, 1, TimeUnit.MINUTES)
        .build()

    override fun getPublicKeyById(keyId: String?): RSAPublicKey? {
        if (keyId == null) return null
        return try {
            provider.get(keyId).publicKey as? RSAPublicKey
        } catch (e: JwkException) {
            log.warn("Cannot get App Check key {}: {}", keyId, e::class.simpleName)
            null
        }
    }

    override fun getPrivateKey(): RSAPrivateKey? = null
    override fun getPrivateKeyId(): String? = null
}
