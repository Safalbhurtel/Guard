package com.safalguard.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.safalguard.app.security.ProtectionConfig
import com.safalguard.app.ui.components.BetaBadge
import com.safalguard.app.ui.components.DarkGlassCard
import com.safalguard.app.ui.components.SafalSwitch
import com.safalguard.app.ui.theme.GlassBorder
import com.safalguard.app.ui.theme.ObsidianBg

@Composable
fun RulesScreen(
    config: ProtectionConfig,
    onTogglePowerMenu: (Boolean) -> Unit,
    onToggleQuickSettings: (Boolean) -> Unit,
    onToggleLowBatteryPing: (Boolean) -> Unit,
    onToggleIntruderPhoto: (Boolean) -> Unit,
    onToggleSaveToGallery: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text(
                text = "Protection Rules",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Changing any rule while armed requires your device lock.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        DarkGlassCard {
            RuleToggleRow(
                title = "Block Power Menu",
                subtitle = "While phone is locked (Beta)",
                checked = config.blockPowerMenu,
                isBeta = true,
                onCheckedChange = onTogglePowerMenu
            )

            RuleDivider()

            RuleToggleRow(
                title = "Block Quick Settings",
                subtitle = "Wi-Fi, Data, Hotspot, Airplane (Beta)",
                checked = config.blockQuickSettings,
                isBeta = true,
                onCheckedChange = onToggleQuickSettings
            )

            RuleDivider()

            RuleToggleRow(
                title = "Low-Battery Last Ping",
                subtitle = "Auto SMS before shutdown",
                checked = config.lowBatteryPingEnabled,
                onCheckedChange = onToggleLowBatteryPing
            )

            RuleDivider()

            RuleToggleRow(
                title = "Failed-Unlock Intruder Photo",
                subtitle = "After 3 wrong attempts",
                checked = config.intruderPhotoEnabled,
                onCheckedChange = onToggleIntruderPhoto
            )

            RuleDivider()

            RuleToggleRow(
                title = "Save Intruder Photos to Gallery",
                subtitle = "Optional copy in Pictures/SafalGuard",
                checked = config.saveIntruderToGallery,
                onCheckedChange = onToggleSaveToGallery
            )
        }
    }
}

@Composable
private fun RuleToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    isBeta: Boolean = false,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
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
        SafalSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun RuleDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 12.dp),
        thickness = 1.dp,
        color = GlassBorder
    )
}
