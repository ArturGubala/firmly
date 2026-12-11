package com.example.firmly.core.di

import com.example.firmly.core.appcheck.AppCheckTokenProvider
import com.example.firmly.core.appcheck.FirebaseAppCheckTokenProvider
import com.example.firmly.core.data.networking.HttpClientFactory
import io.ktor.client.engine.cio.CIO
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val appModule = module {
    single<AppCheckTokenProvider> { FirebaseAppCheckTokenProvider(androidContext()) }
    // CEIDG can take ~15 s (CIO's default timeout), and the backend waits up to 30 s for it.
    single { HttpClientFactory.create(CIO.create { requestTimeout = 35_000 }, get()) }
}
