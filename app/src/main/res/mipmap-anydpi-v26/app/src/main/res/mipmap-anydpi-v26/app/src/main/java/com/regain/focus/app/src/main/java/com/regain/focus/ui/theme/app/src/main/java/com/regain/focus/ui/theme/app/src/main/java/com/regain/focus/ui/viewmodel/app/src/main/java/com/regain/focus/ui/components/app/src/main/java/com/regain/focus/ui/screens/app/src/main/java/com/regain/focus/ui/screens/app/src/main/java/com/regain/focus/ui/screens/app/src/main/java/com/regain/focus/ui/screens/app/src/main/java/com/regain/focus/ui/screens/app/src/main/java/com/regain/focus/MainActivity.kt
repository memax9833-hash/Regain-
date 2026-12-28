package com.regain.focus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.regain.focus.ui.screens.DashboardScreen
import com.regain.focus.ui.screens.FocusGardenScreen
import com.regain.focus.ui.screens.InsightsScreen
import com.regain.focus.ui.screens.LimitsAndSchedulesScreen
import com.regain.focus.ui.screens.OnboardingScreen
import com.regain.focus.ui.theme.RegainBackground
import com.regain.focus.ui.theme.RegainEmerald
import com.regain.focus.ui.theme.RegainFocusTheme
import com.regain.focus.ui.theme.RegainIndigoContainer
import com.regain.focus.ui.theme.RegainTextMuted
import com.regain.focus.ui.theme.RegainTextPrimary
import com.regain.focus.ui.viewmodel.MainViewModel

sealed class RegainTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    data object Home : RegainTab("home", "Home", Icons.Rounded.Home)
    data object Focus : RegainTab("focus", "Focus", Icons.Rounded.Spa)
    data object Limits : RegainTab("limits", "Limits", Icons.Rounded.Schedule)
    data object Insights : RegainTab("insights", "Insights", Icons.Rounded.BarChart)
}

private val bottomTabs = listOf(
    RegainTab.Home,
    RegainTab.Focus,
    RegainTab.Limits,
    RegainTab.Insights
)

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RegainFocusTheme {
                RegainAppRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun RegainAppRoot(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Automatically re-check permissions and refresh screen time when returning from Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
                if (state.onboardingCompleted) {
                    viewModel.refreshAll()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!state.onboardingCompleted) {
        OnboardingScreen(
            permissions = state.permissions,
            onRefreshPermissions = viewModel::refreshPermissions,
            onContinue = viewModel::completeOnboarding
        )
        return
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = RegainBackground,
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xFF0B101D),
                tonalElevation = 0.dp
            ) {
                bottomTabs.forEach { tab ->
                    val selected = currentRoute == tab.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label
                            )
                        },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = RegainEmerald,
                            selectedTextColor = RegainTextPrimary,
                            indicatorColor = RegainIndigoContainer,
                            unselectedIconColor = RegainTextMuted,
                            unselectedTextColor = RegainTextMuted
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = RegainTab.Home.route
            ) {
                composable(RegainTab.Home.route) {
                    DashboardScreen(
                        state = state,
                        onRefresh = viewModel::refreshAll,
                        onOpenPermissions = viewModel::reopenOnboarding,
                        onToggleYouTubeShorts = viewModel::toggleYouTubeShorts,
                        onToggleInstagramReels = viewModel::toggleInstagramReels,
                        onToggleSnapchatSpotlight = viewModel::toggleSnapchatSpotlight,
                        onToggleMindfulPause = viewModel::toggleMindfulPause
                    )
                }
                composable(RegainTab.Focus.route) {
                    FocusGardenScreen(
                        state = state,
                        onStartSession = viewModel::startFocusSession,
                        onPauseSession = viewModel::pauseFocusSession,
                        onResumeSession = viewModel::resumeFocusSession,
                        onStopEarly = viewModel::stopFocusSessionEarly,
                        onToggleStrictMode = viewModel::setStrictMode
                    )
                }
                composable(RegainTab.Limits.route) {
                    LimitsAndSchedulesScreen(
                        state = state,
                        onSearchChange = viewModel::updateSearchQuery,
                        onToggleAppBlocked = viewModel::toggleAppBlocked,
                        onSetAppLimit = viewModel::setAppDailyLimit,
                        onAddSchedule = viewModel::addSchedule,
                        onToggleSchedule = viewModel::toggleSchedule,
                        onDeleteSchedule = viewModel::deleteSchedule
                    )
                }
                composable(RegainTab.Insights.route) {
                    InsightsScreen(state = state)
                }
            }
        }
    }
}
