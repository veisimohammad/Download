package com.example.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.AppContainer
import com.example.R
import com.example.engine.DownloadStatus
import com.example.ui.about.AboutScreen
import com.example.ui.download.DownloadScreen
import com.example.ui.download.DownloadViewModel
import com.example.ui.history.HistoryScreen
import com.example.ui.history.HistoryViewModel
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel

sealed class AppDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    data object Download : AppDestination("download", R.string.nav_download, Icons.Filled.Download, Icons.Outlined.Download)
    data object History : AppDestination("history", R.string.nav_history, Icons.Filled.History, Icons.Outlined.History)
    data object Settings : AppDestination("settings", R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings)
    data object About : AppDestination("about", R.string.nav_about, Icons.Filled.Info, Icons.Outlined.Info)

    companion object {
        val entries = listOf(Download, History, Settings, About)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScaffold(
    container: AppContainer,
    downloadViewModel: DownloadViewModel,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppDestination.Download.route
    val snackbarHostState = remember { SnackbarHostState() }

    val queueTasks by downloadViewModel.queueTasks.collectAsStateWithLifecycle()
    val activeCount = remember(queueTasks) {
        queueTasks.count {
            runCatching { DownloadStatus.valueOf(it.status).isActive }.getOrDefault(false)
        }
    }

    fun navigateTo(dest: AppDestination) {
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                val activeDest = AppDestination.entries.firstOrNull { it.route == currentRoute }
                    ?: AppDestination.Download
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                    title = {
                        Text(
                            text = if (activeDest == AppDestination.Download) {
                                stringResource(R.string.app_name)
                            } else {
                                stringResource(activeDest.labelRes)
                            },
                            style = MaterialTheme.typography.headlineSmall,
                        )
                    },
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                icon = {
                                    NavItemIcon(
                                        dest = dest,
                                        selected = selected,
                                        activeCount = activeCount,
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag("nav_${dest.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                icon = {
                                    NavItemIcon(
                                        dest = dest,
                                        selected = selected,
                                        activeCount = activeCount,
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag("rail_${dest.route}"),
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AppDestination.Download.route,
                    modifier = Modifier.weight(1f),
                ) {
                    composable(AppDestination.Download.route) {
                        DownloadScreen(
                            viewModel = downloadViewModel,
                            storageManager = { container.storageManager },
                            snackbarHostState = snackbarHostState,
                        )
                    }
                    composable(AppDestination.History.route) {
                        val historyViewModel: HistoryViewModel = viewModel(
                            factory = HistoryViewModel.Factory(container),
                        )
                        HistoryScreen(
                            viewModel = historyViewModel,
                            storageManager = container.storageManager,
                            snackbarHostState = snackbarHostState,
                            onRedownloadTriggered = { navigateTo(AppDestination.Download) },
                        )
                    }
                    composable(AppDestination.Settings.route) {
                        val settingsViewModel: SettingsViewModel = viewModel(
                            factory = SettingsViewModel.Factory(container),
                        )
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            snackbarHostState = snackbarHostState,
                        )
                    }
                    composable(AppDestination.About.route) {
                        AboutScreen(
                            crashLogStore = container.crashLogStore,
                            snackbarHostState = snackbarHostState,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavItemIcon(
    dest: AppDestination,
    selected: Boolean,
    activeCount: Int,
) {
    val icon = if (selected) dest.selectedIcon else dest.unselectedIcon
    val desc = stringResource(dest.labelRes)
    if (dest == AppDestination.Download && activeCount > 0) {
        BadgedBox(
            badge = {
                Badge { Text(activeCount.toString()) }
            },
        ) {
            Icon(icon, contentDescription = desc)
        }
    } else {
        Icon(icon, contentDescription = desc)
    }
}
