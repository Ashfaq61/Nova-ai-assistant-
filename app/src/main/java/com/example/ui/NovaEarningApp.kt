package com.example.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Terminal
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LogsRecoveryScreen
import com.example.ui.screens.RepoPushScreen
import com.example.ui.screens.SigningReleasesScreen
import kotlinx.coroutines.launch

object NovaRoutes {
    const val ROUTE_DASHBOARD = "dashboard"
    const val ROUTE_REPO_PUSH = "repo_push"
    const val ROUTE_LOGS_RECOVERY = "logs_recovery"
    const val ROUTE_SIGNING_RELEASES = "signing_releases"
}

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val navItems = listOf(
    NavDestinationItem(
        route = NovaRoutes.ROUTE_DASHBOARD,
        labelRes = R.string.nav_dashboard,
        selectedIcon = Icons.Filled.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard,
        testTag = "nav_dashboard",
    ),
    NavDestinationItem(
        route = NovaRoutes.ROUTE_REPO_PUSH,
        labelRes = R.string.nav_repo,
        selectedIcon = Icons.Filled.CloudUpload,
        unselectedIcon = Icons.Outlined.CloudUpload,
        testTag = "nav_repo_push",
    ),
    NavDestinationItem(
        route = NovaRoutes.ROUTE_LOGS_RECOVERY,
        labelRes = R.string.nav_logs,
        selectedIcon = Icons.Filled.Terminal,
        unselectedIcon = Icons.Outlined.Terminal,
        testTag = "nav_logs_recovery",
    ),
    NavDestinationItem(
        route = NovaRoutes.ROUTE_SIGNING_RELEASES,
        labelRes = R.string.nav_signing,
        selectedIcon = Icons.Filled.NewReleases,
        unselectedIcon = Icons.Outlined.NewReleases,
        testTag = "nav_signing_releases",
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaEarningApp(
    viewModel: MainViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(uiState.statusBannerMessage) {
        val message = uiState.statusBannerMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearBannerMessage()
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val showToastMessage: (String) -> Unit = { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "NOVA EARNING AI • CI/CD",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        modifier = Modifier.navigationBarsPadding(),
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                            val label = stringResource(item.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = label,
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(item.testTag),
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
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                            val label = stringResource(item.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = label,
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = NovaRoutes.ROUTE_DASHBOARD,
                    modifier = Modifier.weight(1f),
                ) {
                    composable(NovaRoutes.ROUTE_DASHBOARD) {
                        DashboardScreen(
                            state = uiState,
                            onSyncNow = { viewModel.syncNow() },
                            onTriggerDebugBuild = { viewModel.triggerApkBuild("debug") },
                            onNavigateToRepoSetup = { navigateTo(NovaRoutes.ROUTE_REPO_PUSH) },
                            onNavigateToLogs = { navigateTo(NovaRoutes.ROUTE_LOGS_RECOVERY) },
                            onNavigateToReleases = { navigateTo(NovaRoutes.ROUTE_SIGNING_RELEASES) },
                            onRerunFailedJobs = { viewModel.rerunFailedWorkflow() },
                        )
                    }
                    composable(NovaRoutes.ROUTE_REPO_PUSH) {
                        RepoPushScreen(
                            state = uiState,
                            onConnectGitHub = { token, repo, isPriv ->
                                viewModel.connectGitHub(token, repo, isPriv)
                            },
                            onCreatePrivateRepo = { repo, isPriv ->
                                viewModel.createPrivateRepo(repo, isPriv)
                            },
                            onPushTemplates = { msg -> viewModel.pushWorkflowAndConfigFiles(msg) },
                            onDisconnect = { viewModel.disconnectGitHub() },
                            onShowMessage = showToastMessage,
                        )
                    }
                    composable(NovaRoutes.ROUTE_LOGS_RECOVERY) {
                        LogsRecoveryScreen(
                            state = uiState,
                            onSelectRun = { run -> viewModel.selectWorkflowRun(run) },
                            onFetchLogs = { viewModel.refreshSelectedRunLogs() },
                            onRerunFailedJobs = { viewModel.rerunFailedWorkflow() },
                            onShowMessage = showToastMessage,
                        )
                    }
                    composable(NovaRoutes.ROUTE_SIGNING_RELEASES) {
                        SigningReleasesScreen(
                            state = uiState,
                            onTriggerReleaseBuild = { viewModel.triggerApkBuild("release") },
                            onShowMessage = showToastMessage,
                        )
                    }
                }
            }
        }
    }
}
