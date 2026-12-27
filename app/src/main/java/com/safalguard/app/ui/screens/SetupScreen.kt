package com.safalguard.app.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.safalguard.app.ui.components.BetaBadge
import com.safalguard.app.ui.components.DarkGlassCard
import com.safalguard.app.ui.components.FlatAccentButton
import com.safalguard.app.ui.components.SkeletonBox
import com.safalguard.app.ui.components.StatusPill
import com.safalguard.app.ui.theme.GlassBorder
import com.safalguard.app.ui.theme.ObsidianBg
import com.safalguard.app.ui.theme.TextMuted
import com.safalguard.app.util.ProtectionReadiness

@Composable
fun SetupScreen(
    isLoading: Boolean,
    readiness: ProtectionReadiness,
    photoCount: Int,
    onOpenAccessibility: () -> Unit,
    onOpenOverlay: () -> Unit,
    onActivateDeviceAdmin: () -> Unit,
    onDeactivateDeviceAdmin: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onRequestBackgroundLocation: () -> Unit,
    onOpenDndAccess: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onOpenIntruderGallery: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Setup & Permissions",
            style = MaterialTheme.typography.headlineSmall
        )

        if (isLoading) {
            DarkGlassCard {
                repeat(5) { idx ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            SkeletonBox(modifier = Modifier.fillMaxWidth(0.55f).height(16.dp))
                            Spacer(modifier = Modifier.height(6.dp))
                            SkeletonBox(modifier = Modifier.fillMaxWidth(0.85f).height(12.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        SkeletonBox(modifier = Modifier.width(74.dp).height(34.dp))
                    }
                    if (idx < 4) SetupDivider()
                }
            }
        } else {
            DarkGlassCard {
                PermissionChecklistRow(
                    title = "Accessibility Service",
                    subtitle = if (readiness.accessibilityNeedsRestart) {
                        "Service stopped in background — toggle Off & On."
                    } else {
                        "Detects Power Menu & Quick Settings while locked (Beta)."
                    },
                    granted = readiness.accessibilityEnabled,
                    isBeta = true,
                    actionLabel = if (readiness.accessibilityNeedsRestart) "Restart" else "Enable",
                    onAction = onOpenAccessibility
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !readiness.accessibilityEnabled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "If greyed out: App Info → ⋮ → Allow restricted settings.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        FlatAccentButton(
                            text = "App Info",
                            onClick = onOpenAppInfo,
                            filled = false
                        )
                    }
                }

                SetupDivider()

                PermissionChecklistRow(
                    title = "System Overlay",
                    subtitle = "Draws the touch-blocking lock shield.",
                    granted = readiness.overlayGranted,
                    actionLabel = "Allow",
                    onAction = onOpenOverlay
                )

                SetupDivider()

                PermissionChecklistRow(
                    title = "Device Admin",
                    subtitle = "Blocks uninstall and counts wrong unlocks.",
                    granted = readiness.deviceAdminActive,
                    actionLabel = if (readiness.deviceAdminActive) "Disable" else "Activate",
                    allowActionWhenGranted = true,
                    onAction = if (readiness.deviceAdminActive) {
                        onDeactivateDeviceAdmin
                    } else {
                        onActivateDeviceAdmin
                    }
                )

                SetupDivider()

                PermissionChecklistRow(
                    title = "SMS, Location, Camera & DND",
                    subtitle = "Offline SMS reply, GPS, intruder photo, and siren.",
                    granted = readiness.allRuntimeExtrasGranted,
                    actionLabel = when {
                        !readiness.smsGranted || !readiness.locationGranted || !readiness.cameraGranted ->
                            "Grant"
                        !readiness.backgroundLocationGranted -> "Bg GPS"
                        else -> "DND"
                    },
                    onAction = when {
                        !readiness.smsGranted || !readiness.locationGranted || !readiness.cameraGranted ->
                            onRequestRuntimePermissions
                        !readiness.backgroundLocationGranted -> onRequestBackgroundLocation
                        else -> onOpenDndAccess
                    }
                )

                SetupDivider()

                PermissionChecklistRow(
                    title = "Ignore Battery Optimization",
                    subtitle = "Keeps protection and SMS receivers reliable while idle.",
                    granted = readiness.batteryUnrestricted,
                    actionLabel = "Exempt",
                    onAction = onRequestBatteryExemption
                )
            }
        }

        DarkGlassCard(
            modifier = Modifier.clickable(onClick = onOpenIntruderGallery)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Intruder Photos",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (photoCount == 0) {
                            "No captures yet • Protected by device lock"
                        } else {
                            "$photoCount captured • Protected by device lock"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Open Intruder Photos",
                    tint = TextMuted
                )
            }
        }
    }
}

@Composable
private fun PermissionChecklistRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    isBeta: Boolean = false,
    allowActionWhenGranted: Boolean = false,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
                if (isBeta) {
                    Spacer(modifier = Modifier.width(8.dp))
                    BetaBadge()
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        if (granted && !allowActionWhenGranted) {
            StatusPill(label = "Granted", active = true)
        } else {
            FlatAccentButton(
                text = actionLabel,
                onClick = onAction,
                filled = !granted
            )
        }
    }
}

@Composable
private fun SetupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 12.dp),
        thickness = 1.dp,
        color = GlassBorder
    )
}
