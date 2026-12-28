package com.example.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.example.MainViewModel
import com.example.ui.components.AnvilFloatingBottomBar
import com.example.ui.components.MineHostScreen
import com.example.ui.theme.*
import com.example.ui.legacy.LegacyServerScreen
import com.example.ui.screens.backups.BackupManagerScreen
import com.example.ui.screens.dashboard.DashboardScreen
import com.example.ui.screens.files.FileManagerScreen
import com.example.ui.screens.files.FilePreviewScreen
import com.example.ui.screens.network.ServerNetworkAccessScreen
import com.example.ui.screens.performance.PerformanceMonitorScreen
import com.example.ui.screens.plugins.MarketplaceScreen
import com.example.ui.screens.plugins.PluginManagerScreen
import com.example.ui.screens.profile.*
import com.example.ui.screens.servers.*
import com.example.ui.screens.datapacks.ServerDatapacksScreen
import com.example.ui.servercreation.GamemodeSelectionScreen
import com.example.ui.servercreation.QuickSetupScreen
import com.example.ui.servercreation.SetupTypeScreen
import com.example.ui.servercreation.gamemodeDisplayName
import com.example.ui.screens.tools.*
import com.example.ui.screens.transfer.PhoneTransferScreen
import com.example.ui.screens.versions.VersionManagerScreen
import com.example.ui.screens.worlds.WorldManagerScreen

@Composable
fun MineHostNavHost(appState: MineHostAppState, viewModel: MainViewModel, modifier: Modifier = Modifier) {
    val route = appState.currentDestination?.route
    val rootRoutes = setOf(
        MineHostDestination.Dashboard.route,
        MineHostDestination.Console.route,
        MineHostDestination.Files.route,
        MineHostDestination.Profile.route
    )
    val snackbar = remember { SnackbarHostState() }
    val startDestination = MineHostDestination.Dashboard.route
    val message by viewModel.operationMessage.collectAsState()
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeOperationMessage() } }

    Box(modifier.fillMaxSize().background(AnvilThemeTokens.colors.background)) {
        Scaffold(
            containerColor = AnvilThemeTokens.colors.background,
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            val safePadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding(),
                start = padding.calculateStartPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                end = padding.calculateEndPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
            )
            // Dashboard draws its own 112dp bottom scroll clearance under the floating pill nav.
            val rootBottomInset = if (route in rootRoutes && route != MineHostDestination.Dashboard.route) 96.dp else 0.dp
            NavHost(
                appState.navController,
                startDestination,
                modifier.padding(safePadding).padding(bottom = rootBottomInset),
            ) {
            composable(MineHostDestination.Dashboard.route) { DashboardScreen(viewModel) { appState.navController.navigate(it) } }
            
            composable(MineHostDestination.Console.route) { 
                ConsoleTabScreen(viewModel) { appState.navController.navigate(it) }
            }

            composable(MineHostDestination.Plugins.route) {
                PluginManagerScreen(
                    viewModel = viewModel,
                    onNavigateToMarketplace = { appState.navController.navigate(MineHostDestination.Marketplace.route) },
                    onBack = { appState.navController.popBackStack() },
                )
            }
            composable(
                MineHostDestination.ServerPlugins.route,
                arguments = listOf(navArgument("serverId") { type = NavType.StringType }),
            ) { entry ->
                val serverId = entry.arguments?.getString("serverId")
                PluginManagerScreen(
                    viewModel = viewModel,
                    onNavigateToMarketplace = { appState.navController.navigate(MineHostDestination.Marketplace.route) },
                    serverId = serverId,
                    onBack = { appState.navController.popBackStack() },
                )
            }
            composable(MineHostDestination.AiAssistantTab.route) { 
                AiAssistantTabScreen(viewModel) { appState.navController.popBackStack() }
            }
            composable(MineHostDestination.Files.route) {
                FileManagerScreen(viewModel) { ownerId, relativePath ->
                    appState.navController.navigate(MineHostDestination.ServerFilePreview.createRoute(ownerId, relativePath))
                }
            }
            composable(
                MineHostDestination.ServerFiles.route,
                arguments = listOf(navArgument("serverId") { type = NavType.StringType })
            ) { entry ->
                FileManagerScreen(viewModel, entry.arguments?.getString("serverId")) { ownerId, relativePath ->
                    appState.navController.navigate(MineHostDestination.ServerFilePreview.createRoute(ownerId, relativePath))
                }
            }
            composable(
                MineHostDestination.ServerFilePreview.route,
                arguments = listOf(
                    navArgument("serverId") { type = NavType.StringType },
                    navArgument("path") { type = NavType.StringType }
                )
            ) { entry ->
                val serverId = entry.arguments?.getString("serverId").orEmpty()
                val relativePath = entry.arguments?.getString("path").orEmpty()
                FilePreviewScreen(
                    viewModel = viewModel,
                    serverId = serverId,
                    relativePath = relativePath,
                    onBack = { appState.navController.popBackStack() }
                )
            }
            composable(MineHostDestination.Profile.route) {
                ProfileScreen(
                    viewModel,
                    { appState.navController.navigate(MineHostDestination.AppSettings.route) },
                    { appState.navController.navigate(MineHostDestination.Account.route) },
                    { appState.navController.navigate(MineHostDestination.Notifications.route) },
                    onRequestTutorialReplay = {
                        appState.navController.navigate(MineHostDestination.ServerCreation.route)
                    },
                    onNavigateToFaqLicenses = {
                        appState.navController.navigate(MineHostDestination.FaqLicenses.route)
                    },
                    onNavigateToBackups = {
                        appState.navController.navigate(MineHostDestination.BackupManager.route)
                    },
                    onNavigateToSignUp = {
                        appState.navController.navigate(MineHostDestination.SignUp.createRoute())
                    },
                    onNavigateToLinkAccount = {
                        appState.navController.navigate(MineHostDestination.LinkAccount.route)
                    },
                    onNavigateToSubscription = {
                        appState.navController.navigate(MineHostDestination.Subscription.route)
                    },
                    onNavigateToChangeSubdomain = {
                        appState.navController.navigate(MineHostDestination.ChangeSubdomain.route)
                    },
                    onNavigateToClaimAddress = {
                        appState.navController.navigate(MineHostDestination.ClaimAddress.route)
                    }
                )
            }
            composable(MineHostDestination.FaqLicenses.route) {
                FaqLicensesScreen(onBack = { appState.navController.popBackStack() })
            }

            composable(MineHostDestination.SetupType.route) {
                SetupTypeScreen(
                    onBack = { appState.navController.popBackStack() },
                    onGuidedSetup = { appState.navController.navigate(MineHostDestination.ServerCreation.route) },
                    onGamemodeSetup = { appState.navController.navigate(MineHostDestination.ServerGamemodeCreation.route) },
                    onFullSetup = { appState.navController.navigate(MineHostDestination.ServerFullCreation.route) },
                    onRestoreBackup = { appState.navController.navigate(MineHostDestination.BackupManager.route) },
                    onPhoneTransfer = { appState.navController.navigate(MineHostDestination.PhoneTransfer.createRoute(null)) },
                    onBenchmark = { appState.navController.navigate(MineHostDestination.Benchmark.route) },
                )
            }
            composable(MineHostDestination.ServerCreation.route) {
                QuickSetupScreen(
                    mainViewModel = viewModel,
                    onBack = { appState.navController.popBackStack() },
                    onDone = { appState.navController.popBackStack() },
                )
            }
            composable(MineHostDestination.ServerGamemodeCreation.route) {
                var gamemodeType by rememberSaveable { mutableStateOf<String?>(null) }
                val selectedGamemode = gamemodeType
                if (selectedGamemode == null) {
                    GamemodeSelectionScreen(
                        onBack = { appState.navController.popBackStack() },
                        onSelect = { gamemodeType = it },
                    )
                } else {
                    QuickSetupScreen(
                        mainViewModel = viewModel,
                        onBack = { gamemodeType = null },
                        onDone = { appState.navController.popBackStack() },
                        isGamemodeMode = true,
                        gamemodeType = selectedGamemode,
                        gamemodeName = gamemodeDisplayName(selectedGamemode),
                    )
                }
            }
            composable(MineHostDestination.ServerFullCreation.route) {
                ServerCreationScreen(viewModel, serverId = null, onBack = { appState.navController.popBackStack() }, onDone = { appState.navController.popBackStack() })
            }
            composable(
                MineHostDestination.ServerEdit.route,
                arguments = listOf(navArgument("serverId") { type = NavType.StringType })
            ) { entry ->
                val serverId = entry.arguments?.getString("serverId")
                ServerCreationScreen(viewModel, serverId = serverId, onBack = { appState.navController.popBackStack() }, onDone = { appState.navController.popBackStack() })
            }
            composable(MineHostDestination.Marketplace.route) { MarketplaceScreen(viewModel) { appState.navController.popBackStack() } }
            composable(MineHostDestination.PerformanceMonitor.route) { PerformanceMonitorScreen(viewModel, { appState.navController.popBackStack() }) }
            composable(MineHostDestination.ServerPerformanceMonitor.route, arguments = listOf(navArgument("serverId") { type = NavType.StringType })) { entry ->
                PerformanceMonitorScreen(viewModel, { appState.navController.popBackStack() }, entry.arguments?.getString("serverId"))
            }
            composable(MineHostDestination.VersionManager.route) { VersionManagerScreen(viewModel, { appState.navController.popBackStack() }) }
            composable(MineHostDestination.ServerVersionManager.route, arguments = listOf(navArgument("serverId") { type = NavType.StringType })) { entry ->
                VersionManagerScreen(viewModel, { appState.navController.popBackStack() }, entry.arguments?.getString("serverId"))
            }
            composable(MineHostDestination.BackupManager.route) { BackupManagerScreen(viewModel, { appState.navController.popBackStack() }) }
            composable(MineHostDestination.ServerBackupManager.route, arguments = listOf(navArgument("serverId") { type = NavType.StringType })) { entry ->
                BackupManagerScreen(viewModel, { appState.navController.popBackStack() }, entry.arguments?.getString("serverId"))
            }
            composable(MineHostDestination.WorldManager.route) { WorldManagerScreen(viewModel, { appState.navController.popBackStack() }) }
            composable(MineHostDestination.ServerWorldManager.route, arguments = listOf(navArgument("serverId") { type = NavType.StringType })) { entry ->
                WorldManagerScreen(viewModel, { appState.navController.popBackStack() }, entry.arguments?.getString("serverId"))
            }
            composable(MineHostDestination.ServerNetworkAccess.route, arguments = listOf(navArgument("serverId") { type = NavType.StringType })) { entry ->
                val serverId = entry.arguments?.getString("serverId").orEmpty()
                ServerNetworkAccessScreen(viewModel, serverId) { appState.navController.popBackStack() }
            }
            composable(MineHostDestination.ServerMapViewer.route, arguments = listOf(navArgument("serverId") { type = NavType.StringType })) { entry ->
                val serverId = entry.arguments?.getString("serverId").orEmpty()
                ServerMapViewerScreen(viewModel, serverId) { appState.navController.popBackStack() }
            }
            composable(MineHostDestination.ServerDatapacks.route, arguments = listOf(navArgument("serverId") { type = NavType.StringType })) { entry ->
                val serverId = entry.arguments?.getString("serverId").orEmpty()
                ServerDatapacksScreen(viewModel, serverId) { appState.navController.popBackStack() }
            }

            composable(MineHostDestination.AppSettings.route) { AppSettingsScreen(viewModel, { appState.navController.navigate(it) }) { appState.navController.popBackStack() } }
            composable(MineHostDestination.BatchDownload.route) { BatchDownloadScreen { appState.navController.popBackStack() } }
            composable(MineHostDestination.Account.route) {
                AccountScreen(
                    viewModel = viewModel,
                    onBack = { appState.navController.popBackStack() },
                    onNavigateToSignUp = { appState.navController.navigate(MineHostDestination.SignUp.createRoute()) },
                    onNavigateToLinkAccount = { appState.navController.navigate(MineHostDestination.LinkAccount.route) },
                    onNavigateToSubscription = { appState.navController.navigate(MineHostDestination.Subscription.route) },
                )
            }
            composable(
                MineHostDestination.SignUp.route,
                arguments = listOf(navArgument("linking") { type = NavType.BoolType; defaultValue = false })
            ) { entry ->
                SignUpScreen(
                    viewModel = viewModel,
                    onBack = { appState.navController.popBackStack() },
                    onNavigateToLogin = {
                        appState.navController.navigate(MineHostDestination.Account.route) {
                            launchSingleTop = true
                        }
                    },
                    isLinking = entry.arguments?.getBoolean("linking") ?: false,
                )
            }
            composable(MineHostDestination.LinkAccount.route) {
                LinkAccountScreen(
                    viewModel = viewModel,
                    onContinueWithEmail = {
                        appState.navController.navigate(MineHostDestination.SignUp.createRoute(linking = true))
                    },
                    onSkip = { appState.navController.popBackStack() },
                )
            }
            composable(MineHostDestination.Subscription.route) {
                SubscriptionScreen(
                    viewModel = viewModel,
                    onBack = { appState.navController.popBackStack() },
                )
            }
            composable(MineHostDestination.ChangeSubdomain.route) {
                ChangeSubdomainScreen(
                    viewModel = viewModel,
                    onBack = { appState.navController.popBackStack() },
                )
            }
            composable(MineHostDestination.ClaimAddress.route) {
                ClaimAddressScreen(
                    viewModel = viewModel,
                    onBack = { appState.navController.popBackStack() },
                    onCreateServer = {
                        appState.navController.navigate(MineHostDestination.SetupType.route)
                    },
                )
            }
            composable(MineHostDestination.Notifications.route) { NotificationsScreen(viewModel) { appState.navController.popBackStack() } }
            composable(MineHostDestination.LegacyServer.route) { LegacyServerScreen(viewModel) }
            composable(MineHostDestination.Benchmark.route) { BenchmarkResultScreen(onBack = { appState.navController.popBackStack() }) }
            composable(
                MineHostDestination.PhoneTransfer.route,
                arguments = listOf(navArgument("serverId") { type = NavType.StringType; defaultValue = "" })
            ) { entry ->
                PhoneTransferScreen(
                    viewModel = viewModel,
                    serverId = entry.arguments?.getString("serverId")?.takeIf { it.isNotBlank() },
                    onBack = { appState.navController.popBackStack() }
                )
            }

            composable(
                MineHostDestination.ServerOverview.route,
                arguments = listOf(navArgument("serverId") { type = NavType.StringType })
            ) { entry ->
                val serverId = entry.arguments?.getString("serverId").orEmpty()
                ServerDetailScreen(
                    viewModel, serverId, { appState.navController.popBackStack() },
                    { appState.navController.navigate(MineHostDestination.LegacyServer.route) },
                    { appState.navController.navigate(MineHostDestination.Activity.createRoute(serverId)) },
                    { appState.navController.navigate(MineHostDestination.AiAssistant.createRoute(serverId)) },
                    { appState.navController.navigate(MineHostDestination.PerformanceRecommendations.createRoute(serverId)) },
                    { appState.navController.navigate(MineHostDestination.CrashAnalysis.createRoute(serverId)) },
                    { appState.navController.navigate(MineHostDestination.ServerHealth.createRoute(serverId)) },
                    { appState.navController.navigate(MineHostDestination.AutoOptimization.createRoute(serverId)) },
                    { appState.navController.navigate(MineHostDestination.ServerBackupManager.createRoute(serverId)) },
                    { appState.navController.navigate(MineHostDestination.ServerWorldManager.createRoute(serverId)) },
                    { appState.navController.navigate(MineHostDestination.ServerNetworkAccess.createRoute(serverId)) },
                    { appState.navController.navigate(MineHostDestination.ServerMapViewer.createRoute(serverId)) },
                    { appState.navController.navigate(MineHostDestination.ServerDatapacks.createRoute(serverId)) },
                    { appState.navController.navigate(MineHostDestination.Benchmark.route) },
                    { appState.navController.navigate(MineHostDestination.PhoneTransfer.createRoute(serverId)) },
                    { appState.navController.navigate(MineHostDestination.ServerEdit.createRoute(serverId)) },
                    { appState.navController.navigate(MineHostDestination.ServerVersionManager.createRoute(serverId)) }
                )
            }

            toolRoute(MineHostDestination.Activity.route) { serverId -> ActivityScreen(viewModel, { appState.navController.popBackStack() }, serverId) }
            toolRoute(MineHostDestination.AiAssistant.route) { serverId -> AiAssistantScreen(viewModel, { appState.navController.popBackStack() }, serverId) }
            toolRoute(MineHostDestination.PerformanceRecommendations.route) { serverId -> PerformanceRecommendationsScreen(viewModel, { appState.navController.popBackStack() }, serverId) }
            toolRoute(MineHostDestination.CrashAnalysis.route) { serverId -> CrashAnalysisScreen(viewModel, { appState.navController.popBackStack() }, serverId) }
            toolRoute(MineHostDestination.ServerHealth.route) { serverId -> ServerHealthScreen(viewModel, { appState.navController.popBackStack() }, serverId) }
            toolRoute(MineHostDestination.AutoOptimization.route) { serverId -> AutoOptimizationScreen(viewModel, { appState.navController.popBackStack() }, serverId) }
            }
        }
        if (route in rootRoutes) {
            AnvilFloatingBottomBar(
                currentRoute = route,
                onNavigate = { appState.navigateToRootDestination(it) },
                onCreate = { appState.navController.navigate(MineHostDestination.SetupType.route) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

private fun androidx.navigation.NavGraphBuilder.toolRoute(route: String, content: @Composable (String) -> Unit) {
    composable(route, arguments = listOf(navArgument("serverId") { type = NavType.StringType })) { entry ->
        content(entry.arguments?.getString("serverId").orEmpty())
    }
}
