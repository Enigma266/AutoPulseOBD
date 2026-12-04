package com.autopulse.obd.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.hilt.navigation.compose.hiltViewModel
import com.autopulse.obd.R
import com.autopulse.obd.ui.screens.DashboardScreen
import com.autopulse.obd.ui.screens.DiagnosticsScreen
import com.autopulse.obd.ui.screens.LiveDataScreen
import com.autopulse.obd.ui.screens.SettingsScreen
import com.autopulse.obd.ui.viewmodel.DiagnosticsViewModel

private data class NavItem(val route: String, val labelRes: Int)

@Composable
fun AutoPulseRoot() {
    val navController = rememberNavController()
    val diagnosticsVm: DiagnosticsViewModel = hiltViewModel()
    val items = listOf(
        NavItem("dashboard", R.string.nav_dashboard),
        NavItem("diagnostics", R.string.nav_diagnostics),
        NavItem("live", R.string.nav_live),
        NavItem("settings", R.string.nav_settings),
    )

    Scaffold(
        bottomBar = {
            NavigationBar {
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = navBackStackEntry?.destination
                items.forEach { item ->
                    val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                    val label = stringResource(item.labelRes)
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(item.route) {
                                popUpTo(navController.graph.startDestinationId) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Text(label.take(1)) },
                        label = { Text(label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "dashboard",
            modifier = Modifier.padding(innerPadding),
        ) {
            composable("dashboard") { DashboardScreen() }
            composable("diagnostics") { DiagnosticsScreen(vm = diagnosticsVm) }
            composable("live") { LiveDataScreen(vm = diagnosticsVm) }
            composable("settings") { SettingsScreen() }
        }
    }
}
