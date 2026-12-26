package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.PunishmentsScreen
import com.example.ui.screens.QuickRepliesScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AdminBlue
import com.example.ui.theme.AdminBlueBright
import com.example.ui.theme.AdminBlueContainer
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.viewmodel.AdminToolsViewModel
import kotlinx.coroutines.delay

enum class AdminRoute(
    val routeId: String,
    val label: String,
    val icon: ImageVector
) {
    DASHBOARD("dashboard", "Главная", Icons.Rounded.Dashboard),
    SCANNER("scanner", "Сканер", Icons.Rounded.Radar),
    REPLIES("replies", "Ответы", Icons.Rounded.QuestionAnswer),
    HISTORY("history", "История", Icons.Rounded.History),
    SETTINGS("settings", "Настройки", Icons.Rounded.Settings),
    PUNISHMENTS("punishments", "Наказания", Icons.Rounded.Shield)
}

private val TopLevelRoutes = listOf(
    AdminRoute.DASHBOARD,
    AdminRoute.SCANNER,
    AdminRoute.REPLIES,
    AdminRoute.HISTORY,
    AdminRoute.SETTINGS
)

@Composable
fun AdminToolsApp(
    initialRoute: String? = null,
    viewModel: AdminToolsViewModel = viewModel()
) {
    var showSplash by remember { mutableStateOf(initialRoute == null) }
    var currentRoute by remember(initialRoute) {
        mutableStateOf(
            when (initialRoute) {
                "settings" -> AdminRoute.SETTINGS
                "scanner" -> AdminRoute.SCANNER
                "punishments" -> AdminRoute.PUNISHMENTS
                "history" -> AdminRoute.HISTORY
                "replies" -> AdminRoute.REPLIES
                else -> AdminRoute.DASHBOARD
            }
        )
    }
    var previousTopRoute by remember { mutableStateOf(AdminRoute.DASHBOARD) }

    LaunchedEffect(Unit) {
        if (showSplash) {
            delay(550)
            showSplash = false
        }
    }

    AnimatedContent(
        targetState = showSplash,
        transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(240)) },
        label = "splash_transition"
    ) { isSplash ->
        if (isSplash) {
            SplashView()
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
                val useRail = maxWidth >= 700.dp

                val openPunishments = {
                    if (currentRoute != AdminRoute.PUNISHMENTS) {
                        previousTopRoute = currentRoute
                    }
                    currentRoute = AdminRoute.PUNISHMENTS
                }

                val contentBlock: @Composable (Modifier) -> Unit = { mod ->
                    Box(
                        modifier = mod
                            .fillMaxSize()
                            .background(ObsidianBg),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 840.dp)
                        ) {
                            when (currentRoute) {
                                AdminRoute.DASHBOARD -> DashboardScreen(
                                    viewModel = viewModel,
                                    onOpenScanner = { currentRoute = AdminRoute.SCANNER },
                                    onOpenPunishments = openPunishments,
                                    onOpenQuickReplies = { currentRoute = AdminRoute.REPLIES }
                                )
                                AdminRoute.SCANNER -> ScannerScreen(viewModel = viewModel)
                                AdminRoute.REPLIES -> QuickRepliesScreen(viewModel = viewModel)
                                AdminRoute.HISTORY -> HistoryScreen(viewModel = viewModel)
                                AdminRoute.SETTINGS -> SettingsScreen(
                                    viewModel = viewModel,
                                    onOpenPunishments = openPunishments,
                                    onOpenScanner = { currentRoute = AdminRoute.SCANNER },
                                    onOpenQuickReplies = { currentRoute = AdminRoute.REPLIES }
                                )
                                AdminRoute.PUNISHMENTS -> PunishmentsScreen(
                                    viewModel = viewModel,
                                    onBack = { currentRoute = previousTopRoute }
                                )
                            }
                        }
                    }
                }

                if (useRail) {
                    Scaffold(
                        containerColor = ObsidianBg,
                        contentWindowInsets = WindowInsets.safeDrawing
                    ) { padding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padding)
                        ) {
                            NavigationRail(containerColor = GraphiteSurface) {
                                Spacer(modifier = Modifier.height(12.dp))
                                TopLevelRoutes.forEach { route ->
                                    val selected = currentRoute == route ||
                                        (currentRoute == AdminRoute.PUNISHMENTS && route == previousTopRoute)
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentRoute = route },
                                        icon = { Icon(route.icon, contentDescription = route.label) },
                                        label = { Text(route.label) },
                                        modifier = Modifier.testTag("nav_${route.routeId}")
                                    )
                                }
                            }
                            contentBlock(Modifier.weight(1f))
                        }
                    }
                } else {
                    Scaffold(
                        containerColor = ObsidianBg,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        bottomBar = {
                            if (currentRoute != AdminRoute.PUNISHMENTS) {
                                NavigationBar(containerColor = GraphiteSurface) {
                                    TopLevelRoutes.forEach { route ->
                                        val selected = currentRoute == route
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { currentRoute = route },
                                            icon = { Icon(route.icon, contentDescription = route.label) },
                                            label = { Text(route.label, maxLines = 1) },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = AdminBlueBright,
                                                selectedTextColor = AdminBlueBright,
                                                indicatorColor = AdminBlueContainer,
                                                unselectedIconColor = TextMuted,
                                                unselectedTextColor = TextMuted
                                            ),
                                            modifier = Modifier.testTag("nav_${route.routeId}")
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        contentBlock(Modifier.padding(innerPadding))
                    }
                }
            }
        }
    }
}

@Composable
private fun SplashView() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = AdminBlueContainer,
                modifier = Modifier.size(84.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = "Логотип Admin Tools",
                        tint = AdminBlue,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }
            Text(
                text = "ADMIN TOOLS",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Text(
                text = "Grand Mobile RP",
                style = MaterialTheme.typography.labelSmall,
                color = AdminBlueBright
            )
        }
    }
}
