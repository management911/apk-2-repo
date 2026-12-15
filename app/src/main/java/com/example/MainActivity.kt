package com.example

import android.content.res.Configuration
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.components.ComposeTextToolbar
import com.example.ui.components.ComposeTextToolbarPopup
import com.example.ui.navigation.AboutRoute
import com.example.ui.navigation.HistoryRoute
import com.example.ui.navigation.InspectorRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.VerdictDetailRoute
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.InspectorScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VerdictDetailScreen
import com.example.ui.theme.Repo2ApkTheme
import com.example.ui.viewmodel.InspectionUiState
import com.example.ui.viewmodel.RepoForgeViewModel
import com.example.util.AndroidProjectExporter
import com.example.util.AppShareHelper
import com.example.util.LocalAppResources
import com.example.util.appString
import com.example.util.configureAppCheck
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            Repo2ApkApp()
        }
    }
}

@Composable
fun Repo2ApkApp(viewModel: RepoForgeViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val languageCode = uiState.settings.languageCode
    val isArabic = languageCode == "ar"

    val baseContext = LocalContext.current
    val localizedResources = remember(baseContext, languageCode) {
        val locale = Locale(languageCode)
        val config = Configuration(baseContext.resources.configuration).apply {
            setLocales(LocaleList(locale))
            setLayoutDirection(locale)
        }
        baseContext.createConfigurationContext(config).resources
    }

    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
    val composeTextToolbar = remember { ComposeTextToolbar() }

    CompositionLocalProvider(
        LocalAppResources provides localizedResources,
        LocalLayoutDirection provides layoutDirection,
        LocalTextToolbar provides composeTextToolbar,
    ) {
        Repo2ApkTheme {
            ComposeTextToolbarPopup(toolbar = composeTextToolbar)
            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry?.destination
            val snackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(uiState.userMessage) {
                val msg = uiState.userMessage
                if (!msg.isNullOrBlank()) {
                    snackbarHostState.showSnackbar(msg)
                    viewModel.consumeUserMessage()
                }
            }

            val isDetailScreen = currentDestination?.hasRoute<VerdictDetailRoute>() == true
            val isInspectorSelected = currentDestination?.hasRoute<InspectorRoute>() == true
            val isHistorySelected = currentDestination?.hasRoute<HistoryRoute>() == true
            val isSettingsSelected = currentDestination?.hasRoute<SettingsRoute>() == true
            val isAboutSelected = currentDestination?.hasRoute<AboutRoute>() == true

            val navigateTopLevel: (Any) -> Unit = { route ->
                navController.navigate(route) {
                    popUpTo<InspectorRoute> { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 600.dp

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (!useNavigationRail && !isDetailScreen) {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = isInspectorSelected,
                                    onClick = { navigateTopLevel(InspectorRoute) },
                                    icon = {
                                        Icon(
                                            imageVector = if (isInspectorSelected) Icons.Filled.Search else Icons.Outlined.Search,
                                            contentDescription = appString(R.string.nav_inspector),
                                        )
                                    },
                                    label = { Text(appString(R.string.nav_inspector)) },
                                    modifier = Modifier.testTag("nav_inspector"),
                                )
                                NavigationBarItem(
                                    selected = isHistorySelected,
                                    onClick = { navigateTopLevel(HistoryRoute) },
                                    icon = {
                                        Icon(
                                            imageVector = if (isHistorySelected) Icons.Filled.History else Icons.Outlined.History,
                                            contentDescription = appString(R.string.nav_history),
                                        )
                                    },
                                    label = { Text(appString(R.string.nav_history)) },
                                    modifier = Modifier.testTag("nav_history"),
                                )
                                NavigationBarItem(
                                    selected = isSettingsSelected,
                                    onClick = { navigateTopLevel(SettingsRoute) },
                                    icon = {
                                        Icon(
                                            imageVector = if (isSettingsSelected) Icons.Filled.Settings else Icons.Outlined.Settings,
                                            contentDescription = appString(R.string.nav_settings),
                                        )
                                    },
                                    label = { Text(appString(R.string.nav_settings)) },
                                    modifier = Modifier.testTag("nav_settings"),
                                )
                                NavigationBarItem(
                                    selected = isAboutSelected,
                                    onClick = { navigateTopLevel(AboutRoute) },
                                    icon = {
                                        Icon(
                                            imageVector = if (isAboutSelected) Icons.Filled.Info else Icons.Outlined.Info,
                                            contentDescription = appString(R.string.nav_about),
                                        )
                                    },
                                    label = { Text(appString(R.string.nav_about)) },
                                    modifier = Modifier.testTag("nav_about"),
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        if (useNavigationRail && !isDetailScreen) {
                            NavigationRail {
                                NavigationRailItem(
                                    selected = isInspectorSelected,
                                    onClick = { navigateTopLevel(InspectorRoute) },
                                    icon = {
                                        Icon(
                                            imageVector = if (isInspectorSelected) Icons.Filled.Search else Icons.Outlined.Search,
                                            contentDescription = appString(R.string.nav_inspector),
                                        )
                                    },
                                    label = { Text(appString(R.string.nav_inspector)) },
                                )
                                NavigationRailItem(
                                    selected = isHistorySelected,
                                    onClick = { navigateTopLevel(HistoryRoute) },
                                    icon = {
                                        Icon(
                                            imageVector = if (isHistorySelected) Icons.Filled.History else Icons.Outlined.History,
                                            contentDescription = appString(R.string.nav_history),
                                        )
                                    },
                                    label = { Text(appString(R.string.nav_history)) },
                                )
                                NavigationRailItem(
                                    selected = isSettingsSelected,
                                    onClick = { navigateTopLevel(SettingsRoute) },
                                    icon = {
                                        Icon(
                                            imageVector = if (isSettingsSelected) Icons.Filled.Settings else Icons.Outlined.Settings,
                                            contentDescription = appString(R.string.nav_settings),
                                        )
                                    },
                                    label = { Text(appString(R.string.nav_settings)) },
                                )
                                NavigationRailItem(
                                    selected = isAboutSelected,
                                    onClick = { navigateTopLevel(AboutRoute) },
                                    icon = {
                                        Icon(
                                            imageVector = if (isAboutSelected) Icons.Filled.Info else Icons.Outlined.Info,
                                            contentDescription = appString(R.string.nav_about),
                                        )
                                    },
                                    label = { Text(appString(R.string.nav_about)) },
                                )
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = InspectorRoute,
                            modifier = Modifier.weight(1f),
                        ) {
                            composable<InspectorRoute> {
                                val latestResult = (uiState.inspectionState as? InspectionUiState.Success)?.result
                                    ?: uiState.selectedResult
                                InspectorScreen(
                                    repoUrlInput = uiState.repoUrlInput,
                                    inspectionState = uiState.inspectionState,
                                    lastResult = latestResult,
                                    onUrlChanged = viewModel::onUrlInputChanged,
                                    onClearUrl = viewModel::clearUrlInput,
                                    onInspectClick = {
                                        viewModel.inspectRepository { result ->
                                            navController.navigate(VerdictDetailRoute(result.fullName))
                                        }
                                    },
                                    onInspectSample = { sampleUrl ->
                                        viewModel.inspectRepository(urlOverride = sampleUrl) { result ->
                                            navController.navigate(VerdictDetailRoute(result.fullName))
                                        }
                                    },
                                    onOpenResult = { fullName ->
                                        viewModel.selectResult(fullName)
                                        navController.navigate(VerdictDetailRoute(fullName))
                                    },
                                )
                            }

                            composable<HistoryRoute> {
                                HistoryScreen(
                                    history = uiState.history,
                                    onSelectResult = { fullName ->
                                        viewModel.selectResult(fullName)
                                        navController.navigate(VerdictDetailRoute(fullName))
                                    },
                                    onDeleteItem = viewModel::deleteHistoryItem,
                                    onClearAll = viewModel::clearHistory,
                                )
                            }

                            composable<SettingsRoute> {
                                SettingsScreen(
                                    settings = uiState.settings,
                                    tokenVerifyState = uiState.tokenVerifyState,
                                    onLanguageSelected = viewModel::setLanguage,
                                    onAutoBuildToggle = viewModel::setAutoBuildAndExportApk,
                                    onSaveToken = viewModel::verifyAndSaveToken,
                                    onRemoveToken = viewModel::removeToken,
                                )
                            }

                            composable<AboutRoute> {
                                AboutScreen(
                                    onFeedback = viewModel::showUserMessage,
                                )
                            }

                            composable<VerdictDetailRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<VerdictDetailRoute>()
                                val result = uiState.selectedResult?.takeIf { it.fullName == route.fullName }
                                    ?: uiState.history.firstOrNull { it.fullName == route.fullName }

                                if (result != null) {
                                    VerdictDetailScreen(
                                        result = result,
                                        isArabic = isArabic,
                                        hasGitHubToken = uiState.settings.githubToken.isNotBlank(),
                                        githubUsername = uiState.settings.githubUsername,
                                        cloudBuildState = uiState.cloudBuildState,
                                        isDownloadingArtifact = uiState.isDownloadingArtifact,
                                        isRetryingAi = uiState.isRetryingAi,
                                        isExportingProject = uiState.isExportingProject,
                                        downloadedApkPath = uiState.downloadedApkPath,
                                        downloadedApkFile = uiState.downloadedApkFile,
                                        exportedProjectPath = uiState.exportedProjectPath,
                                        exportedProjectZipFile = uiState.exportedProjectZipFile,
                                        onBack = { navController.popBackStack() },
                                        onGoToSettings = {
                                            navController.navigate(SettingsRoute) {
                                                popUpTo<InspectorRoute> { saveState = true }
                                                launchSingleTop = true
                                            }
                                        },
                                        onStartCloudBuild = { viewModel.startCloudBuild(result) },
                                        onRefreshBuildStatus = viewModel::refreshCloudBuildStatus,
                                        onDownloadArtifact = viewModel::downloadBuiltArtifactApk,
                                        onShareBuiltApk = { apkFile ->
                                            AppShareHelper.shareApkFile(baseContext, apkFile).onFailure { err ->
                                                viewModel.showUserMessage(err.message ?: "Share failed")
                                            }
                                        },
                                        onExportProjectZip = { viewModel.exportConvertedAndroidProject(result) },
                                        onShareProjectZip = { zipFile ->
                                            AndroidProjectExporter.shareBundleZip(baseContext, zipFile).onFailure { err ->
                                                viewModel.showUserMessage(err.message ?: "Share failed")
                                            }
                                        },
                                        onRetryAi = { viewModel.retryAiGeneration(result) },
                                        onFeedback = viewModel::showUserMessage,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
