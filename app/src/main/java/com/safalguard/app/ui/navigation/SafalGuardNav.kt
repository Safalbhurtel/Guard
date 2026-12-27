package com.safalguard.app.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.safalguard.app.security.ProtectionConfig
import com.safalguard.app.ui.screens.HomeScreen
import com.safalguard.app.ui.screens.IntruderGalleryScreen
import com.safalguard.app.ui.screens.RulesScreen
import com.safalguard.app.ui.screens.SetupScreen
import com.safalguard.app.ui.screens.SmsScreen
import com.safalguard.app.ui.theme.AccentEmerald
import com.safalguard.app.ui.theme.GlassBorder
import com.safalguard.app.ui.theme.ObsidianBg
import com.safalguard.app.ui.theme.ObsidianNavBg
import com.safalguard.app.ui.theme.TextMuted
import com.safalguard.app.util.ProtectionReadiness
import java.io.File

private enum class TopTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    HOME("home", "Home", Icons.Rounded.Shield),
    RULES("rules", "Rules", Icons.Rounded.Lock),
    SMS("sms", "SMS", Icons.Rounded.Sms),
    SETUP("setup", "Setup", Icons.Rounded.Settings)
}

private const val ROUTE_GALLERY = "intruder_gallery"

@Composable
fun SafalGuardRoot(
    isLoading: Boolean,
    readiness: ProtectionReadiness,
    config: ProtectionConfig,
    isTestingGps: Boolean,
    intruderPhotos: List<File>,
    onToggleArmed: () -> Unit,
    onTogglePowerMenu: (Boolean) -> Unit,
    onToggleQuickSettings: (Boolean) -> Unit,
    onToggleLowBatteryPing: (Boolean) -> Unit,
    onToggleIntruderPhoto: (Boolean) -> Unit,
    onToggleSaveToGallery: (Boolean) -> Unit,
    onAddContact: (String) -> Boolean,
    onPickFromContacts: () -> Unit,
    onRemoveContact: (String) -> Unit,
    onSaveKeywords: (String, String) -> Unit,
    onTestOfflineGps: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenOverlay: () -> Unit,
    onActivateDeviceAdmin: () -> Unit,
    onDeactivateDeviceAdmin: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onRequestBackgroundLocation: () -> Unit,
    onOpenDndAccess: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onAuthorizeGalleryOpen: (onAuthorized: () -> Unit) -> Unit,
    onExportPhotoToGallery: (File) -> Unit,
    onDeletePhoto: (File) -> Unit,
    onClearAllPhotos: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = currentDestination?.route != ROUTE_GALLERY

    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                Column(
                    modifier = Modifier
                        .background(ObsidianNavBg)
                        .navigationBarsPadding()
                ) {
                    HorizontalDivider(thickness = 1.dp, color = GlassBorder)
                    NavigationBar(
                        containerColor = ObsidianNavBg,
                        tonalElevation = 0.dp
                    ) {
                        TopTab.entries.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any {
                                it.route == tab.route
                            } == true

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
                                label = {
                                    Text(
                                        text = tab.label,
                                        fontSize = 11.sp
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = AccentEmerald,
                                    selectedTextColor = AccentEmerald,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted,
                                    indicatorColor = AccentEmerald.copy(alpha = 0.14f)
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .statusBarsPadding()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = TopTab.HOME.route,
                enterTransition = { EnterTransition.None },
                exitTransition = { ExitTransition.None }
            ) {
                composable(TopTab.HOME.route) {
                    HomeScreen(
                        isLoading = isLoading,
                        readiness = readiness,
                        config = config,
                        onToggleArmed = onToggleArmed
                    )
                }

                composable(TopTab.RULES.route) {
                    RulesScreen(
                        config = config,
                        onTogglePowerMenu = onTogglePowerMenu,
                        onToggleQuickSettings = onToggleQuickSettings,
                        onToggleLowBatteryPing = onToggleLowBatteryPing,
                        onToggleIntruderPhoto = onToggleIntruderPhoto,
                        onToggleSaveToGallery = onToggleSaveToGallery
                    )
                }

                composable(TopTab.SMS.route) {
                    SmsScreen(
                        config = config,
                        isTestingGps = isTestingGps,
                        onAddContact = onAddContact,
                        onPickFromContacts = onPickFromContacts,
                        onRemoveContact = onRemoveContact,
                        onSaveKeywords = onSaveKeywords,
                        onTestOfflineGps = onTestOfflineGps
                    )
                }

                composable(TopTab.SETUP.route) {
                    SetupScreen(
                        isLoading = isLoading,
                        readiness = readiness,
                        photoCount = intruderPhotos.size,
                        onOpenAccessibility = onOpenAccessibility,
                        onOpenOverlay = onOpenOverlay,
                        onActivateDeviceAdmin = onActivateDeviceAdmin,
                        onDeactivateDeviceAdmin = onDeactivateDeviceAdmin,
                        onRequestRuntimePermissions = onRequestRuntimePermissions,
                        onRequestBackgroundLocation = onRequestBackgroundLocation,
                        onOpenDndAccess = onOpenDndAccess,
                        onRequestBatteryExemption = onRequestBatteryExemption,
                        onOpenAppInfo = onOpenAppInfo,
                        onOpenIntruderGallery = {
                            onAuthorizeGalleryOpen {
                                navController.navigate(ROUTE_GALLERY) {
                                    launchSingleTop = true
                                }
                            }
                        }
                    )
                }

                composable(ROUTE_GALLERY) {
                    IntruderGalleryScreen(
                        photos = intruderPhotos,
                        onBack = { navController.popBackStack() },
                        onExportToGallery = onExportPhotoToGallery,
                        onDeletePhoto = onDeletePhoto,
                        onClearAll = onClearAllPhotos
                    )
                }
            }
        }
    }
}
