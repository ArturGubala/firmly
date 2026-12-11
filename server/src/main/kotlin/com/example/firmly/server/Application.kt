package com.example.firmly.server

import com.auth0.jwt.interfaces.RSAKeyProvider
import com.example.firmly.server.cache.ResponseCache
import com.example.firmly.server.cache.SingleFlight
import com.example.firmly.server.ceidg.CeidgClient
import com.example.firmly.server.ceidg.CeidgProxy
import com.example.firmly.server.config.ServerConfig
import com.example.firmly.server.limit.UpstreamBudget
import com.example.firmly.server.routes.ErrorCode
import com.example.firmly.server.routes.ceidgRoutes
import com.example.firmly.server.routes.respondError
import com.example.firmly.server.security.APP_CHECK_AUTH
import com.example.firmly.server.security.AppCheckVerifier
import com.example.firmly.server.security.FirebaseAppCheckKeys
import com.example.firmly.server.security.appCheck
import io.ktor.client.HttpClient
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.authenticate
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.calllogging.processingTimeMillis
import io.ktor.server.plugins.forwardedheaders.XForwardedHeaders
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.ratelimit.RateLimit
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import org.slf4j.LoggerFactory
import org.slf4j.event.Level
import kotlin.time.Duration.Companion.minutes

private val log = LoggerFactory.getLogger("com.example.firmly.server.Application")

private val CLIENT_RATE_LIMIT = RateLimitName("per-client")

fun main() {
    val config = ServerConfig.fromEnv()
    log.info("Starting with {}", config)
    embeddedServer(Netty, port = config.port, host = "0.0.0.0") {
        module(config)
    }.start(wait = true)
}

/** Things tests replace: the network towards CEIDG and Firebase, and the clock. */
class ServerDependencies(
    val ceidgHttpClient: HttpClient = CeidgClient.httpClient(),
    val appCheckKeys: RSAKeyProvider = FirebaseAppCheckKeys(),
    val clock: () -> Long = System::currentTimeMillis,
)

fun Application.module(config: ServerConfig, dependencies: ServerDependencies = ServerDependencies()) {
    val proxy = CeidgProxy(
        client = CeidgClient(dependencies.ceidgHttpClient, config.ceidgBaseUrl, config.ceidgToken),
        cache = ResponseCache(config.cache, dependencies.clock),
        budget = UpstreamBudget(config.budget, dependencies.clock),
        singleFlight = SingleFlight(scope = this),
    )
    monitor.subscribe(ApplicationStopped) { dependencies.ceidgHttpClient.close() }

    // The server runs behind Caddy, which sets X-Forwarded-For to the real client IP.
    install(XForwardedHeaders)

    install(CallLogging) {
        level = Level.INFO
        // Path only: query strings hold NIPs and names (personal data), so they never reach the logs.
        format { call ->
            "${call.request.httpMethod.value} ${call.request.path()} -> " +
                "${call.response.status()?.value} in ${call.processingTimeMillis()} ms"
        }
    }

    install(StatusPages) {
        exception<Throwable> { call, cause ->
            log.error("Unhandled error on {}", call.request.path(), cause)
            call.respondError(HttpStatusCode.InternalServerError, ErrorCode.INTERNAL)
        }
        status(HttpStatusCode.NotFound) { call, status ->
            call.respondError(status, ErrorCode.NOT_FOUND)
        }
        status(HttpStatusCode.Unauthorized) { call, status ->
            call.respondError(status, ErrorCode.UNAUTHORIZED)
        }
    }

    // Per device/IP, so one client cannot use up the shared CEIDG budget for everyone.
    install(RateLimit) {
        register(CLIENT_RATE_LIMIT) {
            rateLimiter(limit = config.perClientRequestsPerMinute, refillPeriod = 1.minutes)
            requestKey { call -> call.request.origin.remoteHost }
        }
    }

    val enforceAppCheck = config.appCheck.enforce
    if (enforceAppCheck) {
        val verifier = AppCheckVerifier(
            projectNumber = requireNotNull(config.appCheck.projectNumber),
            allowedAppIds = config.appCheck.allowedAppIds,
            keyProvider = dependencies.appCheckKeys,
        )
        install(Authentication) { appCheck(verifier) }
    } else {
        log.warn("App Check is NOT enforced (APPCHECK_ENFORCE=false). Use this only for local development.")
    }

    routing {
        get("/health") {
            call.respondText("OK")
        }
        rateLimit(CLIENT_RATE_LIMIT) {
            withAppCheck(enforceAppCheck) {
                ceidgRoutes(proxy)
            }
        }
    }
}

private fun Route.withAppCheck(enforce: Boolean, build: Route.() -> Unit) {
    if (enforce) authenticate(APP_CHECK_AUTH, build = build) else build()
}
