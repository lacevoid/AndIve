package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.ai.configureAppCheck
import com.example.ui.screens.AgentScreen
import com.example.ui.screens.McpScreen
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.SafetyScreen
import com.example.ui.theme.DeskDiveTheme
import com.example.viewmodel.DeskDiveViewModel

private const val ROUTE_AGENT = "agent"
private const val ROUTE_MODELS = "models"
private const val ROUTE_MCP = "mcp"
private const val ROUTE_SAFETY = "safety"

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_TABS = listOf(
    NavTab(ROUTE_AGENT, R.string.nav_agent, Icons.Filled.SmartToy, Icons.Outlined.SmartToy, "nav_agent"),
    NavTab(ROUTE_MODELS, R.string.nav_models, Icons.Filled.Memory, Icons.Outlined.Memory, "nav_models"),
    NavTab(ROUTE_MCP, R.string.nav_mcp, Icons.Filled.Hub, Icons.Outlined.Hub, "nav_mcp"),
    NavTab(ROUTE_SAFETY, R.string.nav_safety, Icons.Filled.Security, Icons.Outlined.Security, "nav_safety")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI or ViewModel initialization
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val viewModel: DeskDiveViewModel = viewModel()
            val safetySettings by viewModel.safetySettings.collectAsStateWithLifecycle()

            DeskDiveTheme(darkTheme = safetySettings.darkThemePreferred) {
                DeskDiveAppShell(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun DeskDiveAppShell(viewModel: DeskDiveViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val agentState by viewModel.agentState.collectAsStateWithLifecycle()
    val modelProfiles by viewModel.modelProfiles.collectAsStateWithLifecycle()
    val actionLogs by viewModel.actionLogs.collectAsStateWithLifecycle()
    val safetySettings by viewModel.safetySettings.collectAsStateWithLifecycle()
    val mcpState by viewModel.mcpState.collectAsStateWithLifecycle()
    val pingResult by viewModel.pingState.collectAsStateWithLifecycle()
    val isPinging by viewModel.isPinging.collectAsStateWithLifecycle()
    val accessibilityConnected by viewModel.accessibilityConnected.collectAsStateWithLifecycle()
    val activePackage by viewModel.activePackage.collectAsStateWithLifecycle()

    val activeProfile = modelProfiles.firstOrNull { it.isActive }
    val tomlPreview = viewModel.generateToml()

    fun navigateToTab(route: String) {
        navController.navigate(route) {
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
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        NAV_TABS.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            val label = stringResource(tab.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        NAV_TABS.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            val label = stringResource(tab.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_AGENT
                    ) {
                        composable(ROUTE_AGENT) {
                            AgentScreen(
                                agentState = agentState,
                                activeProfile = activeProfile,
                                safetySettings = safetySettings,
                                accessibilityConnected = accessibilityConnected,
                                onPromptChange = viewModel::updatePrompt,
                                onSelectTargetSource = viewModel::selectTargetSource,
                                onPickGalleryImage = { uri -> viewModel.loadGalleryUri(context, uri) },
                                onCameraBitmap = viewModel::setCameraBitmap,
                                onRunAgent = viewModel::runAgentOnFrame,
                                onEmergencyStop = { viewModel.triggerEmergencyStop() },
                                onPhysicalTakeover = viewModel::onPhysicalTakeoverInterrupt,
                                onApproveConfirm = viewModel::approvePendingAction,
                                onRejectConfirm = viewModel::rejectPendingAction,
                                onToggleAccessibilityExec = viewModel::setAccessibilityExecution,
                                onToggleSandboxWifi = viewModel::toggleSandboxWifi,
                                onToggleSandboxSync = viewModel::toggleSandboxSync,
                                onToggleSandboxDiagnostics = viewModel::toggleSandboxDiagnostics
                            )
                        }
                        composable(ROUTE_MODELS) {
                            ModelsScreen(
                                profiles = modelProfiles,
                                pingResult = pingResult,
                                isPinging = isPinging,
                                tomlConfigText = tomlPreview,
                                onActivateProfile = viewModel::activateProfile,
                                onSaveProfile = viewModel::saveProfile,
                                onDeleteProfile = viewModel::deleteProfile,
                                onTestEndpoint = viewModel::testEndpoint
                            )
                        }
                        composable(ROUTE_MCP) {
                            McpScreen(
                                mcpState = mcpState,
                                remoteMcpEndpoint = safetySettings.remoteMcpEndpoint,
                                actionLogs = actionLogs,
                                onSelectTool = viewModel::selectMcpTool,
                                onUpdateParams = viewModel::updateMcpParams,
                                onInvokeTool = viewModel::invokeSelectedMcpTool,
                                onProbeRemoteMcp = viewModel::probeRemoteMcpServer,
                                onClearLogs = viewModel::clearLogs
                            )
                        }
                        composable(ROUTE_SAFETY) {
                            SafetyScreen(
                                safetySettings = safetySettings,
                                accessibilityConnected = accessibilityConnected,
                                activePackage = activePackage,
                                onUpdateSafety = viewModel::updateSafety,
                                onAddKeyword = viewModel::addSensitiveKeyword,
                                onRemoveKeyword = viewModel::removeSensitiveKeyword,
                                onResetDefaults = viewModel::resetSafetyDefaults
                            )
                        }
                    }
                }
            }
        }
    }
}
