package com.example.firmly.server.security

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.auth0.jwt.interfaces.RSAKeyProvider
import com.example.firmly.server.TEST_PROJECT_NUMBER
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.util.Date

/** Signs App Check-like tokens with a local RSA key, standing in for Firebase. */
object TestAppCheckTokens {
    const val KEY_ID = "test-key"
    const val APP_ID = "1:$TEST_PROJECT_NUMBER:android:abc123"

    private val keyPair: KeyPair = newKeyPair()

    val keyProvider: RSAKeyProvider = object : RSAKeyProvider {
        override fun getPublicKeyById(keyId: String?): RSAPublicKey? =
            if (keyId == KEY_ID) keyPair.public as RSAPublicKey else null
        override fun getPrivateKey(): RSAPrivateKey? = null
        override fun getPrivateKeyId(): String? = null
    }

    fun newKeyPair(): KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    fun token(
        projectNumber: String = TEST_PROJECT_NUMBER,
        audience: Array<String> = arrayOf("projects/$projectNumber", "projects/firmly-test"),
        subject: String = APP_ID,
        expiresInSeconds: Long = 3600,
        keyId: String = KEY_ID,
        signingKeys: KeyPair = keyPair,
    ): String {
        val now = System.currentTimeMillis()
        return JWT.create()
            .withHeader(mapOf("typ" to "JWT"))
            .withKeyId(keyId)
            .withIssuer("https://firebaseappcheck.googleapis.com/$projectNumber")
            .withAudience(*audience)
            .withSubject(subject)
            .withIssuedAt(Date(now))
            .withExpiresAt(Date(now + expiresInSeconds * 1000))
            .sign(Algorithm.RSA256(signingKeys.public as RSAPublicKey, signingKeys.private as RSAPrivateKey))
    }
}
