package com.minehosting.xeldev.id.core.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.minehosting.xeldev.id.runtime.RuntimeState
import com.minehosting.xeldev.id.ui.backup.BackupScreen
import com.minehosting.xeldev.id.ui.console.ConsoleScreen
import com.minehosting.xeldev.id.ui.files.FilesScreen
import com.minehosting.xeldev.id.ui.monitoring.MonitoringScreen
import com.minehosting.xeldev.id.ui.network.NetworkScreen
import com.minehosting.xeldev.id.ui.setup.SetupScreen
import com.minehosting.xeldev.id.ui.components.minehost
import com.minehosting.xeldev.id.ui.dashboard.DashboardScreen
import com.minehosting.xeldev.id.ui.servers.ServersScreen
import com.minehosting.xeldev.id.ui.settings.SettingsScreen

enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    DASHBOARD("dashboard", "Dashboard", Icons.Default.Home),
    SERVERS("servers", "Servers", Icons.Default.List),
    CONSOLE("console", "Console", Icons.Default.Edit),
    FILES("files", "Files", Icons.Default.Share),
    NETWORK("network", "Network", Icons.Default.Call),
    MONITORING("monitoring", "Monitoring", Icons.Default.Info),
    BACKUPS("backups", "Backups", Icons.Default.Lock),
    SETTINGS("settings", "Settings", Icons.Default.Settings)
}

private const val MORE = "more"
private const val SETUP = "setup"

@Composable
fun MinehostApp() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    val wide = LocalConfiguration.current.screenWidthDp >= 600

    fun go(route: String) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    val app = minehost()
    val startDest = remember { if (app.runtimeManager.state.value == RuntimeState.Installed) Destination.DASHBOARD.route else SETUP }

    val graph: @Composable (Modifier) -> Unit = { mod ->
        NavHost(nav, startDestination = startDest, modifier = mod) {
            composable(SETUP) { SetupScreen(onFinished = { go(Destination.DASHBOARD.route) }, onSkip = { go(Destination.DASHBOARD.route) }) }
            composable(Destination.DASHBOARD.route) { DashboardScreen(onCreateServer = { go(Destination.SERVERS.route) }, onOpenSetup = { go(SETUP) }) }
            composable(Destination.SERVERS.route) { ServersScreen() }
            composable(Destination.CONSOLE.route) { ConsoleScreen() }
            composable(Destination.FILES.route) { FilesScreen() }
            composable(Destination.NETWORK.route) { NetworkScreen() }
            composable(Destination.MONITORING.route) { MonitoringScreen() }
            composable(Destination.BACKUPS.route) { BackupScreen() }
            composable(Destination.SETTINGS.route) { SettingsScreen(onOpenSetup = { go(SETUP) }) }
            composable(MORE) { MoreScreen(onOpen = ::go) }
        }
    }

    if (wide) {
        Row(Modifier.fillMaxSize()) {
            NavigationRail {
                Destination.entries.forEach { d ->
                    NavigationRailItem(
                        selected = current == d.route, onClick = { go(d.route) },
                        icon = { Icon(d.icon, d.label) }, label = { Text(d.label) }
                    )
                }
            }
            Scaffold { pad -> graph(Modifier.padding(pad)) }
        }
    } else {
        val primary = listOf(Destination.DASHBOARD, Destination.SERVERS, Destination.CONSOLE, Destination.FILES)
        Scaffold(bottomBar = {
            NavigationBar {
                primary.forEach { d ->
                    NavigationBarItem(
                        selected = current == d.route, onClick = { go(d.route) },
                        icon = { Icon(d.icon, d.label) }, label = { Text(d.label) }
                    )
                }
                NavigationBarItem(
                    selected = current == MORE || current in listOf("network", "monitoring", "backups", "settings"),
                    onClick = { go(MORE) },
                    icon = { Icon(Icons.Default.Menu, "Lainnya") }, label = { Text("Lainnya") }
                )
            }
        }) { pad -> graph(Modifier.padding(pad)) }
    }
}

@Composable
private fun MoreScreen(onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        listOf(Destination.NETWORK, Destination.MONITORING, Destination.BACKUPS, Destination.SETTINGS).forEach { d ->
            ListItem(
                headlineContent = { Text(d.label) },
                leadingContent = { Icon(d.icon, null) },
                modifier = Modifier.fillMaxWidth().clickable { onOpen(d.route) }
            )
        }
    }
}
