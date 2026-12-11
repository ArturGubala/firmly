import com.android.build.gradle.internal.cxx.configure.gradleLocalProperties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.jetbrains.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Firebase (App Check) is configured by app/google-services.json from the Firebase console.
// Without it the app still builds and runs, just without App Check (fine against a local
// backend started with APPCHECK_ENFORCE=false).
if (file("google-services.json").exists()) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
}

android {
    namespace = "com.example.firmly"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.firmly"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The app talks only to our backend (:server), which holds the CEIDG token.
    // URLs can be overridden in local.properties (API_BASE_URL_DEBUG / API_BASE_URL_RELEASE).
    val localProperties = gradleLocalProperties(rootDir, providers)

    buildTypes {
        debug {
            // 10.0.2.2 is the host machine as seen from the Android emulator (./gradlew :server:run).
            val baseUrl = localProperties.getProperty("API_BASE_URL_DEBUG") ?: "http://10.0.2.2:8080/v1/"
            buildConfigField("String", "BASE_URL", "\"$baseUrl\"")
        }
        release {
            // TODO: replace with the real domain of the backend before publishing.
            val baseUrl = localProperties.getProperty("API_BASE_URL_RELEASE") ?: "https://api.firmly.invalid/v1/"
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            buildConfigField("String", "BASE_URL", "\"$baseUrl\"")
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
    testOptions {
        // Ktor's Android logger calls android.util.Log, which is a stub in local unit tests.
        unitTests.isReturnDefaultValues = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.bundles.compose)
    debugImplementation(libs.bundles.compose.debug)

    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive.navigationSuite)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.tracing.ktx)

    implementation(libs.bundles.koin)

    implementation(libs.bundles.ktor)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.kotlinx.coroutines.test)

    implementation(libs.androidx.navigation.compose)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    implementation(libs.androidx.compose.ui.googlefonts)

    implementation(libs.numberpicker)
}
