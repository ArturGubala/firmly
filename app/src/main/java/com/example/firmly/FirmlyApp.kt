package com.example.firmly

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import com.example.firmly.contractors.data.di.contractorModule
import com.example.firmly.core.appcheck.AppCheck
import com.example.firmly.contractors.di.contractorViewModelModule
import com.example.firmly.core.database.di.databaseModule
import com.example.firmly.core.datastore.di.dataStoreModule
import com.example.firmly.core.di.appModule
import com.example.firmly.core.presentation.components.FirmlyBackground
import com.example.firmly.core.presentation.navigation.FirmlyNavHost
import com.example.firmly.core.presentation.navigation.FirmlyNavigationSuiteScaffold
import com.example.firmly.core.presentation.navigation.TopLevelDestination
import com.example.firmly.home.di.homeViewModelModule
import com.example.firmly.search.di.searchViewModelModule
import com.example.firmly.settings.di.settingsViewModelModule
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin

class FirmlyCore: Application() {
    override fun onCreate() {
        super.onCreate()
        AppCheck.install(this)
        startKoin {
            androidLogger()
            androidContext(this@FirmlyCore)
            modules(
                appModule,
                dataStoreModule,
                contractorModule,
                searchViewModelModule,
                databaseModule,
                contractorViewModelModule,
                homeViewModelModule,
                settingsViewModelModule
            )
        }
    }
}

@Composable
fun FirmlyApp(
    appState: FirmlyAppState,
    modifier: Modifier = Modifier,
) {
    FirmlyBackground(modifier) {
        FirmlyApp(
            appState = appState,
            modifier = modifier,
            windowAdaptiveInfo = currentWindowAdaptiveInfo(),
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FirmlyApp(
    appState: FirmlyAppState,
    modifier: Modifier = Modifier,
    windowAdaptiveInfo: WindowAdaptiveInfo = currentWindowAdaptiveInfo(),
) {
    val currentDestination = appState.currentDestination

    FirmlyNavigationSuiteScaffold(
        navigationSuiteItems = {
            appState.topLevelDestinations.forEach { destination ->
                val selected = currentDestination
                    .isTopLevelDestinationInHierarchy(destination)
                item(
                    selected = selected,
                    onClick = { appState.navigateToTopLevelDestination(destination) },
                    icon = {
                        Icon(
                            imageVector = destination.unselectedIcon,
                            contentDescription = null,
                        )
                    },
                    selectedIcon = {
                        Icon(
                            imageVector = destination.selectedIcon,
                            contentDescription = null,
                        )
                    },
                    label = { Text(stringResource(destination.iconTextId)) },
                    modifier = Modifier
                        .testTag("NiaNavItem"),
                )
            }
        },
    ) {
        Scaffold(
            modifier = modifier.semantics {
                testTagsAsResourceId = true
            },
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { padding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Horizontal,
                        ),
                    ),
            ) {

                FirmlyNavHost(
                    appState = appState,
                )
            }
        }
    }
}

private fun NavDestination?.isTopLevelDestinationInHierarchy(destination: TopLevelDestination) =
    this?.hierarchy?.any {
        it.route?.contains(destination.name, true) ?: false
    } == true
